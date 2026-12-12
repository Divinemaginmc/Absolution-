#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
from inventory_dependencies import inventory

class InventoryTests(unittest.TestCase):
    def test_resolution_and_missing_pom(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            folder = root/'org.example'/'alpha'/'2.0'/'hash'
            folder.mkdir(parents=True)
            (folder/'alpha.pom').write_text('''<project xmlns="http://maven.apache.org/POM/4.0.0"><licenses><license><name>Example</name><url>https://example.org/license</url></license></licenses></project>''')
            graph = '+--- org.example:alpha:1.0 -> 2.0\n\\--- org.example:beta:3.0\n+--- org.example:alpha:{prefer 2.0}\n'
            result = inventory(graph, root)
            self.assertEqual(len(result), 2)
            self.assertEqual(result[0]['version'], '2.0')
            self.assertEqual(result[0]['declared_licenses'][0]['name'], 'Example')
            self.assertEqual(result[1]['declared_licenses'], [])
    def test_malformed_pom_is_unknown(self):
        with tempfile.TemporaryDirectory() as tmp:
            root = Path(tmp)
            folder = root/'org.example'/'alpha'/'2.0'/'hash'
            folder.mkdir(parents=True)
            (folder/'broken.pom').write_text('<project>')
            self.assertFalse(inventory('+--- org.example:alpha:2.0\n', root)[0]['declared_licenses'])

if __name__ == '__main__': unittest.main()
