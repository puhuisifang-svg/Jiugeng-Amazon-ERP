"""Read reviewed candidate files via git objects, never import/execute candidate code."""
import hashlib
import json
from pathlib import Path
import re
import subprocess
import sys

from deploy_contract import HOST_FILES, MIGRATIONS, JAVA_MIGRATIONS, migration_names, validate_contract
from provider_config import CONFIG_PATH


def read_contract(revision, cwd=None):
    if not re.fullmatch('[0-9a-f]{40}', revision):
        raise ValueError('Full SHA required')
    def git(*args):
        return subprocess.check_output(['git', *args], cwd=cwd, timeout=30)
    # A candidate must already be reachable from this repository's fetched remote refs.
    refs = git('for-each-ref', '--format=%(refname)', '--contains', revision, 'refs/remotes/origin/').splitlines()
    if not refs:
        raise ValueError('Candidate is not on an origin branch')
    files = git('ls-tree', '-r', '--name-only', revision, MIGRATIONS, JAVA_MIGRATIONS).decode().splitlines()
    policy = json.loads(git('show', revision + ':' + CONFIG_PATH))
    contract = {'schema': 2, 'providerConfig': policy,
                'tools': {name: hashlib.sha256(git('show', revision + ':scripts/production/' + name)).hexdigest()
                          for name in HOST_FILES},
                'migrations': migration_names(files)}
    validate_contract(contract)
    return contract


if __name__ == '__main__':
    Path(sys.argv[2]).write_text(json.dumps(read_contract(sys.argv[1]), indent=2) + '\n')
