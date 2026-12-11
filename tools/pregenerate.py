#!/usr/bin/env python3
"""Generate the complete authored map on a local Fabric server, with resumable batches."""
import argparse
import contextlib
import fcntl
import gzip
import hashlib
import io
import json
import os
from pathlib import Path
import re
import socket
import struct
import time
import uuid


def read_nbt(path):
    """Read the standard Java level.dat types without third-party dependencies."""
    stream = io.BytesIO(gzip.decompress(path.read_bytes()))
    def take(n):
        value = stream.read(n)
        if len(value) != n:
            raise ValueError('Truncated level.dat')
        return value
    def number(fmt):
        return struct.unpack('>' + fmt, take(struct.calcsize('>' + fmt)))[0]
    def string():
        return take(number('H')).decode('utf-8')
    def count():
        n = number('i')
        if not 0 <= n <= 20_000_000:
            raise ValueError('Invalid NBT array length')
        return n
    def payload(tag):
        if tag in (1, 2, 3, 4, 5, 6):
            return number({1:'b', 2:'h', 3:'i', 4:'q', 5:'f', 6:'d'}[tag])
        if tag == 7:
            return list(take(count()))
        if tag == 8:
            return string()
        if tag == 9:
            kind, size = number('B'), count()
            return [payload(kind) for _ in range(size)]
        if tag == 10:
            result = {}
            while (kind := number('B')) != 0:
                name = string()
                result[name] = payload(kind)
            return result
        if tag in (11, 12):
            return [number('i' if tag == 11 else 'q') for _ in range(count())]
        raise ValueError(f'Unsupported NBT type {tag}')
    if number('B') != 10:
        raise ValueError('level.dat root must be a compound')
    string()
    return payload(10)


def bounds(divisor):
    return -1024 // divisor, -768 // divisor, 1536 // divisor, 768 // divisor


def batches(divisor, side=4):
    x0, z0, x1, z1 = bounds(divisor)
    for z in range(z0, z1, side):
        for x in range(x0, x1, side):
            yield [(cx, cz) for cz in range(z, min(z+side, z1))
                   for cx in range(x, min(x+side, x1))]


class Rcon:
    def __init__(self, port, password, timeout=120):
        self.sock = socket.create_connection(('127.0.0.1', port), timeout)
        self.serial = 0
        ident = self.send(3, password)
        while True:
            response_id, kind, _ = self.receive()
            if response_id == -1:
                self.sock.close()
                raise RuntimeError('RCON authentication failed')
            if response_id == ident and kind == 2:
                break

    def send(self, kind, text):
        self.serial += 1
        body = struct.pack('<ii', self.serial, kind) + text.encode() + b'\0\0'
        self.sock.sendall(struct.pack('<i', len(body)) + body)
        return self.serial

    def receive(self):
        def exact(n):
            chunks = bytearray()
            while len(chunks) < n:
                chunk = self.sock.recv(n-len(chunks))
                if not chunk:
                    raise ConnectionError('RCON disconnected')
                chunks.extend(chunk)
            return bytes(chunks)
        size = struct.unpack('<i', exact(4))[0]
        if not 10 <= size <= 1_000_000:
            raise ValueError('Invalid RCON frame')
        data = exact(size)
        ident, kind = struct.unpack('<ii', data[:8])
        return ident, kind, data[8:-2].decode('utf-8', errors='replace')

    def command(self, text):
        ident = self.send(2, text)
        # Commands here have short replies, not list/help output.
        while True:
            response_id, kind, response = self.receive()
            if response_id == ident and kind == 0:
                return response

    def close(self):
        self.sock.close()


class Generator:
    def __init__(self, rcon, state, checkpoint, timeout=180):
        self.rcon, self.state, self.checkpoint, self.timeout = rcon, state, checkpoint, timeout
        self.storage = 'sundered_sea:pregen'
        self.marker = uuid.uuid4().hex
        self.rcon.command(f'data modify storage {self.storage} ready set value "{self.marker}"')

    def persist(self):
        temp = self.checkpoint.with_suffix('.tmp')
        with temp.open('w') as f:
            json.dump(self.state, f, indent=2)
            f.flush()
            os.fsync(f.fileno())
        temp.replace(self.checkpoint)

    def success(self, command):
        self.rcon.command(f'execute store success storage {self.storage} ok byte 1 run {command}')
        response = self.rcon.command(f'data get storage {self.storage} ok')
        match = re.search(r':\s*([01])b\s*$', response)
        if not match:
            raise RuntimeError(f'Cannot read command result: {response}')
        return match[1] == '1'

    def cleanup(self):
        # Never use "forceload remove all": preserve the server's existing tickets.
        rectangle = self.state.get('rectangle')
        if rectangle:
            self.rcon.command(f'execute in minecraft:overworld run forceload remove {rectangle}')
        for x, z in self.state.get('owned', []):
            self.rcon.command(f'execute in minecraft:overworld run forceload remove {x*16} {z*16}')
        if (rectangle or self.state.get('owned')) and not self.success('save-all flush'):
            raise RuntimeError('Could not save force-load cleanup; ownership journal retained')
        self.state.pop('rectangle', None)
        self.state['owned'] = []
        self.persist()

    def run_batch(self, chunks):
        # A single range command is safe when the server confirms there are no
        # existing tickets. Otherwise retain the per-chunk ownership checks.
        pending = chunks
        if self.state.get('side', 4) > 4:
            tickets = self.rcon.command('execute in minecraft:overworld run forceload query')
            if tickets.startswith('No force loaded chunks were found in '):
                x0, z0 = chunks[0]
                x1, z1 = chunks[-1]
                rectangle = f'{x0*16} {z0*16} {x1*16} {z1*16}'
                self.state['rectangle'] = rectangle
                self.persist()
                if not self.success(f'execute in minecraft:overworld run forceload add {rectangle}'):
                    raise RuntimeError('Server rejected the force-load rectangle')
                pending = []
        for x, z in pending:
            if self.success(f'execute in minecraft:overworld run forceload query {x*16} {z*16}'):
                continue
            # Journal ownership first so an interruption cannot leave an untracked ticket.
            self.state['owned'].append([x, z])
            self.persist()
            if not self.success(f'execute in minecraft:overworld run forceload add {x*16} {z*16}'):
                raise RuntimeError('Could not force-load chunk; check server force-load limit')
        deadline = time.monotonic() + self.timeout
        for start in range(0, len(chunks), 32):
            group = chunks[start:start+32]
            checks = ' '.join(f'if loaded {x*16} 64 {z*16}' for x, z in group)
            command = f'execute in minecraft:overworld {checks} run data get storage {self.storage} ready'
            while self.marker not in self.rcon.command(command):
                if time.monotonic() >= deadline:
                    raise TimeoutError('Chunk generation timed out; rerun to resume this batch')
                time.sleep(.5)
        # Persist generated chunks before advancing the checkpoint.
        if not self.success('save-all flush'):
            raise RuntimeError('Server did not confirm a successful save')
        self.cleanup()
        self.state['next_batch'] += 1
        self.persist()


def properties(path):
    result = {}
    for line in path.read_text().splitlines():
        if line.strip() and not line.lstrip().startswith(('#', '!')) and '=' in line:
            key, value = line.split('=', 1)
            result[key.strip()] = value.strip()
    return result


def world_info(server):
    props = properties(server / 'server.properties')
    world = (server / props.get('level-name', 'world')).resolve()
    data = read_nbt(world / 'level.dat')['Data']
    settings = data.get('WorldGenSettings')
    if settings is None:
        settings = read_nbt(world / 'data/minecraft/world_gen_settings.dat')['data']
    gen = settings['dimensions']['minecraft:overworld']['generator']
    biome = gen.get('biome_source', {})
    if biome.get('type') != 'sundered_sea:map':
        raise ValueError('This server world does not use the Sundered Sea generator')
    divisor = biome.get('divisor', 1)
    if divisor not in (1, 2, 3, 4):
        raise ValueError('Unsupported map divisor')
    identity = {'world': str(world), 'seed': settings['seed'], 'generator': gen}
    fingerprint = hashlib.sha256(json.dumps(identity, sort_keys=True).encode()).hexdigest()
    return props, world, divisor, fingerprint, identity['seed']


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument('--server', type=Path, help='Local running Fabric server directory')
    parser.add_argument('--plan', choices=['full', 'half', 'third', 'quarter'], help='Show size only; no server connection')
    parser.add_argument('--timeout', type=int, default=180, help='Seconds allowed per batch')
    parser.add_argument('--max-batches', type=int, help='Stop cleanly after this many batches')
    args = parser.parse_args()
    if args.plan:
        divisor = {'full':1, 'half':2, 'third':3, 'quarter':4}[args.plan]
        x0, z0, x1, z1 = bounds(divisor)
        print(f'{(x1-x0)*16:,} × {(z1-z0)*16:,} blocks; {(x1-x0)*(z1-z0):,} chunks')
        return
    if not args.server:
        parser.error('--server or --plan is required')
    if args.timeout <= 0 or (args.max_batches is not None and args.max_batches <= 0):
        parser.error('timeout and max-batches must be positive')
    props, world, divisor, fingerprint, seed = world_info(args.server.resolve())
    if props.get('enable-rcon') != 'true' or not props.get('rcon.password'):
        parser.error('Enable RCON with a password in server.properties and restart the server')
    checkpoint = world / 'sundered-pregen.json'
    with (world / 'sundered-pregen.lock').open('a') as lock:
        fcntl.flock(lock, fcntl.LOCK_EX | fcntl.LOCK_NB)
        state = json.loads(checkpoint.read_text()) if checkpoint.exists() else {
            'fingerprint': fingerprint, 'side': 16, 'next_batch': 0, 'owned': []}
        if state['fingerprint'] != fingerprint:
            raise RuntimeError('Checkpoint belongs to a different world or generator')
        with contextlib.closing(Rcon(int(props.get('rcon.port', 25575)), props['rcon.password'])) as rcon:
            if re.findall(r'-?\d+',rcon.command('seed')) != [str(seed)]:
                raise RuntimeError('Connected server seed does not match the selected world')
            runner = Generator(rcon, state, checkpoint, args.timeout)
            runner.cleanup()  # Recover tickets from an interrupted run.
            x0, z0, x1, z1 = bounds(divisor)
            total = (x1 - x0) * (z1 - z0)
            side = state.get('side', 4)  # Legacy checkpoints use 4-by-4 ordering.
            done = 0
            try:
                for index, batch in enumerate(batches(divisor, side)):
                    if index < state['next_batch']:
                        continue
                    runner.run_batch(batch)
                    done += 1
                    completed = min(total, state['next_batch']*side**2)
                    print(f'{completed:,}/{total:,} chunks saved ({completed/total:.1%})', flush=True)
                    if args.max_batches and done >= args.max_batches:
                        break
            except KeyboardInterrupt:
                print('Stopping after the current operation; preserving resume progress.', flush=True)
            finally:
                # A disconnected server keeps the journal for recovery on the next run.
                runner.cleanup()
            if state['next_batch']*side**2 >= total:
                print('Complete: the entire authored rectangle has been generated and saved.')
            else:
                print('Paused; repeat the same command to resume.')


if __name__ == '__main__':
    main()
