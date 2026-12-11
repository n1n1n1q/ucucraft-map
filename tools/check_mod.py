#!/usr/bin/env python3
"""Run the headless 26.3 registry and cave-density integration check."""
from pathlib import Path
import subprocess
import argparse

root = Path(__file__).resolve().parents[1]
parser=argparse.ArgumentParser()
parser.add_argument('--build-name',choices=['build','build-26.3','build-26.4'],default='build')
args=parser.parse_args()
build = root / 'mod' / args.build_name
java = Path((build / 'java.txt').read_text())
classpath = (build / 'classpath.txt').read_text()
sources = sorted((root / 'mod/src/test/java').rglob('*.java'))
subprocess.run([str(java.with_name('javac')), '--release', '25', '-cp', classpath,
                '-d', str(build / 'classes'), *map(str, sources)], check=True)
subprocess.run([str(java), '-Xmx3G', '-Djava.awt.headless=true', '-cp', classpath,
                'sea.WorldgenCheck', str(build / 'resources')], cwd=build, check=True)
subprocess.run([str(java), '-Xmx1G', '-Djava.awt.headless=true', '-cp', classpath,
                'sea.TerrainShapeCheck', str(root / 'dist')], cwd=build, check=True)
subprocess.run([str(java), '-Xmx1G', '-Djava.awt.headless=true', '-cp', classpath,
                'sea.MegaHeightCheck', str(root / 'dist')], cwd=build, check=True)
