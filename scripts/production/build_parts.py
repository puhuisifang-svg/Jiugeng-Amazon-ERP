"""Bind parallel build outputs to this exact Production run, attempt and SHA."""
import argparse
import hashlib
import json
import os
from pathlib import Path
import re
import shutil

BACKEND = 'deliverables/backend/sprint-0/jiugeng-erp-backend/target/jiugeng-erp-backend-0.0.1-SNAPSHOT.jar'
OUTPUTS = {'backend': BACKEND, 'frontend': 'frontend/dist'}


def identity(revision, component):
    if not re.fullmatch('[0-9a-f]{40}', revision) or component not in OUTPUTS:
        raise ValueError('Invalid build identity')
    run, attempt = os.environ['GITHUB_RUN_ID'], os.environ['GITHUB_RUN_ATTEMPT']
    if not run.isdecimal() or not attempt.isdecimal():
        raise ValueError('Invalid run identity')
    return dict(schema=1, revision=revision, component=component, buildRun=run, buildAttempt=attempt)


def hashes(root):
    if root.is_symlink() or not root.is_dir():
        raise ValueError('Invalid build output root')
    files = {}
    for path in sorted(root.rglob('*')):
        if path.is_symlink():
            raise ValueError('Symlink in build output')
        if path.is_file():
            files[path.relative_to(root).as_posix()] = hashlib.sha256(path.read_bytes()).hexdigest()
        elif not path.is_dir():
            raise ValueError('Invalid build output')
    return files


def capture(repo, destination, revision, component):
    proof = identity(revision, component)
    source = repo / OUTPUTS[component]
    destination.mkdir(parents=True, exist_ok=False)
    if component == 'backend':
        (destination / 'payload').mkdir()
        shutil.copy2(source, destination / 'payload/backend.jar')
    else:
        shutil.copytree(source, destination / 'payload', symlinks=True)
    proof['files'] = hashes(destination / 'payload')
    if not proof['files']:
        raise ValueError('Empty build output')
    (destination / 'part.json').write_text(json.dumps(proof, indent=2) + '\n')


def assemble(repo, parts, revision):
    # Validate both components before restoring any file for packaging.
    for component in OUTPUTS:
        root = parts / component
        proof = json.loads((root / 'part.json').read_text())
        if any(proof.get(key) != value for key, value in identity(revision, component).items()):
            raise ValueError('Build identity mismatch')
        actual = hashes(root / 'payload')
        if not actual or proof.get('files') != actual:
            raise ValueError('Build output checksum mismatch')
        if component == 'backend' and set(actual) != {'backend.jar'}:
            raise ValueError('Unexpected backend output')
        if component == 'frontend' and 'index.html' not in actual:
            raise ValueError('Missing frontend entry')
    for component, output in OUTPUTS.items():
        target = repo / output
        target.parent.mkdir(parents=True, exist_ok=True)
        if component == 'backend':
            shutil.copy2(parts / component / 'payload/backend.jar', target)
        else:
            shutil.copytree(parts / component / 'payload', target)


if __name__ == '__main__':
    parser = argparse.ArgumentParser()
    parser.add_argument('action', choices=('capture', 'assemble'))
    parser.add_argument('repo', type=Path)
    parser.add_argument('parts', type=Path)
    parser.add_argument('revision')
    parser.add_argument('--component', choices=tuple(OUTPUTS))
    args = parser.parse_args()
    if args.action == 'capture':
        capture(args.repo, args.parts, args.revision, args.component)
    else:
        assemble(args.repo, args.parts, args.revision)
