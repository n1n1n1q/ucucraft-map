"""No server required: exercise durable checkpoints, ownership and interrupted runs."""
import gzip
import json
from pathlib import Path
import struct
import tempfile
import unittest
from unittest.mock import patch
from pregenerate import Generator, Rcon, batches, bounds, read_nbt, world_info


class FakeRcon:
    def __init__(self):
        self.forced = {(0, 0)}
        self.commands = []
        self.ok = False
        self.saved = 0
        self.loaded = True
        self.fail_save = False

    def command(self, command):
        self.commands.append(command)
        if 'ready set value' in command:
            self.marker = command.split('"')[1]
        if command.endswith(' ok'):
            return 'Storage has the following contents: ' + ('1b' if self.ok else '0b')
        if 'run forceload query' in command:
            x, z = map(int, command.split()[-2:])
            self.ok = (x//16, z//16) in self.forced
        elif 'run forceload add' in command:
            x, z = map(int, command.split()[-2:])
            self.forced.add((x//16, z//16))
            self.ok = True
        elif 'run forceload remove' in command:
            x, z = map(int, command.split()[-2:])
            self.forced.discard((x//16, z//16))
        elif 'run save-all flush' in command:
            self.ok = not self.fail_save
            self.saved += int(self.ok)
        elif 'if loaded' in command:
            return self.marker if self.loaded else 'Test failed'
        return 'ok'


class PregenTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.path = Path(self.tmp.name)/'checkpoint.json'
        self.rcon = FakeRcon()
        self.state = {'fingerprint':'test', 'next_batch':0, 'owned':[]}
        self.runner = Generator(self.rcon, self.state, self.path, timeout=1)

    def test_bounds_and_complete_unique_coverage(self):
        for divisor in (1,2,4):
            x0,z0,x1,z1 = bounds(divisor)
            count = 0
            last = None
            for batch in batches(divisor):
                self.assertEqual(len(batch),16)
                self.assertEqual(len(set(batch)),16)
                self.assertTrue(all(x0<=x<x1 and z0<=z<z1 for x,z in batch))
                last = batch
                count += len(batch)
            self.assertEqual(count,3932160//divisor**2)
            self.assertEqual(last[-1],(x1-1,z1-1))

    def test_save_then_checkpoint_and_preserve_existing_tickets(self):
        self.runner.run_batch([(0,0),(1,0)])
        self.assertEqual(self.rcon.forced,{(0,0)})
        self.assertEqual(self.rcon.saved,2)  # generation and ticket removal
        self.assertEqual(json.loads(self.path.read_text())['next_batch'],1)
        self.assertFalse(self.state['owned'])

    def test_failed_save_does_not_advance(self):
        self.rcon.fail_save = True
        with self.assertRaises(RuntimeError):
            self.runner.run_batch([(1,0)])
        self.assertEqual(self.state['next_batch'],0)
        self.assertEqual(json.loads(self.path.read_text())['owned'],[[1,0]])
        self.rcon.fail_save = False
        self.runner.cleanup()
        self.assertEqual(self.rcon.forced,{(0,0)})

    def test_timeout_and_resume_same_batch(self):
        self.rcon.loaded=False
        with patch('pregenerate.time.monotonic',side_effect=[0,2]):
            with self.assertRaises(TimeoutError):
                self.runner.run_batch([(1,0)])
        self.assertEqual(self.state['next_batch'],0)
        resumed = Generator(self.rcon,json.loads(self.path.read_text()),self.path)
        resumed.cleanup()
        self.rcon.loaded=True
        resumed.run_batch([(1,0)])
        self.assertEqual(resumed.state['next_batch'],1)
        self.assertEqual(self.rcon.forced,{(0,0)})

    def test_cleanup_failure_keeps_recovery_journal(self):
        self.state['owned']=[[1,0]]
        self.runner.persist()
        self.rcon.fail_save=True
        with self.assertRaises(RuntimeError):
            self.runner.cleanup()
        self.assertEqual(json.loads(self.path.read_text())['owned'],[[1,0]])

    def test_rcon_fragmented_frames_and_authentication(self):
        def frame(ident,kind,text):
            body=struct.pack('<ii',ident,kind)+text.encode()+b'\0\0'
            return struct.pack('<i',len(body))+body
        class Socket:
            def __init__(self,data):
                self.data=data
                self.sent=[]
            def recv(self,n):
                size=min(n,3)
                result,self.data=self.data[:size],self.data[size:]
                return result
            def sendall(self,data):
                self.sent.append(data)
            def close(self):
                pass
        connection=Socket(frame(1,0,'')+frame(1,2,'')+frame(2,0,'Saved the game'))
        with patch('pregenerate.socket.create_connection',return_value=connection):
            client=Rcon(25575,'test-password')
            self.assertEqual(client.command('save-all flush'),'Saved the game')
        self.assertIn(b'save-all flush',connection.sent[-1])
        bad=Socket(frame(-1,2,''))
        with patch('pregenerate.socket.create_connection',return_value=bad):
            with self.assertRaisesRegex(RuntimeError,'authentication'):
                Rcon(25575,'incorrect')

    def test_nbt_reader(self):
        # Compound root -> Data compound -> seed long, divisor int, name string.
        def name(s):
            return struct.pack('>H',len(s))+s.encode()
        raw=b'\x0a'+name('')+b'\x0a'+name('Data')
        raw+=b'\x04'+name('seed')+struct.pack('>q',-987654321)
        raw+=b'\x03'+name('divisor')+struct.pack('>i',4)
        raw+=b'\x08'+name('name')+name('quarter')+b'\0\0'
        path=Path(self.tmp.name)/'level.dat'
        path.write_bytes(gzip.compress(raw))
        self.assertEqual(read_nbt(path)['Data'],{'seed':-987654321,'divisor':4,'name':'quarter'})

    def test_world_info_legacy_and_split_settings_match(self):
        server = Path(self.tmp.name)
        (server / 'server.properties').write_text('level-name=test-world\n')
        world = (server / 'test-world').resolve()
        settings = {'seed': -123, 'dimensions': {'minecraft:overworld': {
            'generator': {'biome_source': {'type': 'sundered_sea:map', 'divisor': 4}}}}}
        with patch('pregenerate.read_nbt', return_value={'Data': {'WorldGenSettings': settings}}):
            legacy = world_info(server)
        with patch('pregenerate.read_nbt', side_effect=[{'Data': {}}, {'data': settings}]) as reader:
            current = world_info(server)
        self.assertEqual(legacy, current)
        self.assertEqual(current[2], 4)
        self.assertEqual(current[4], -123)
        self.assertEqual(reader.call_args.args[0], world / 'data/minecraft/world_gen_settings.dat')


if __name__ == '__main__':
    unittest.main()
