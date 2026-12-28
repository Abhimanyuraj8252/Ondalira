#!/usr/bin/env python3
"""Build a CycloneDX 1.5 inventory of the resolved Gradle runtime graph."""
import json
import re
import sys
from pathlib import Path
from urllib.parse import quote


def ref(coords):
    group, name, version = coords
    if not name:
        raise ValueError('missing component name')
    if group and version:
        return 'pkg:maven/{}/{}@{}'.format(*(quote(v, safe='') for v in coords))
    if group or version:
        raise ValueError('incomplete external module coordinates')
    return 'project:' + quote(name, safe='')


def build(graph, revision):
    if not re.fullmatch('[0-9a-f]{40}', revision):
        raise ValueError('invalid commit')
    root = ref(graph['root'])
    nodes = {}
    dependencies = {}
    for row in graph['rows']:
        key = ref(row['id'])
        if key in nodes:
            raise ValueError('duplicate component')
        group, name, version = row['id']
        component = {'type': 'library', 'bom-ref': key, 'name': name}
        if group:
            component.update(group=group, version=version, purl=key)
        nodes[key] = component
        dependencies[key] = sorted({ref(edge) for edge in row['edges']})
    if root not in nodes or not any(k.startswith('pkg:maven/') for k in nodes):
        raise ValueError('incomplete runtime inventory')
    if any(edge not in nodes for children in dependencies.values() for edge in children):
        raise ValueError('unknown dependency')
    nodes.pop(root)
    return {
        'bomFormat': 'CycloneDX', 'specVersion': '1.5', 'version': 1,
        'metadata': {'component': {'type': 'application', 'name': 'Ondalira',
                                  'version': revision, 'bom-ref': root}},
        'components': [nodes[k] for k in sorted(nodes)],
        'dependencies': [{'ref': k, 'dependsOn': dependencies[k]} for k in sorted(dependencies)]
    }


if __name__ == '__main__':
    print(json.dumps(build(json.loads(Path(sys.argv[1]).read_text()), sys.argv[2]), indent=2))
