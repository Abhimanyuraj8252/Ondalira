import unittest
from sbom import build


class InventoryTest(unittest.TestCase):
    def test_graph(self):
        app = ['', ':app', '']
        lib = ['org.example', 'parser', '1.0+rc']
        graph = {'root': app, 'rows': [{'id': app, 'edges': [lib, lib]}, {'id': lib, 'edges': []}]}
        bom = build(graph, 'a' * 40)
        self.assertEqual(bom['components'][0]['purl'], 'pkg:maven/org.example/parser@1.0%2Brc')
        self.assertEqual(sum(len(d['dependsOn']) for d in bom['dependencies']), 1)
        graph['rows'].reverse()
        self.assertEqual(build(graph, 'a' * 40), bom)
        graph['rows'][0]['edges'].append(['missing', 'artifact', '2'])
        with self.assertRaises(ValueError):
            build(graph, 'a' * 40)


if __name__ == '__main__':
    unittest.main()
