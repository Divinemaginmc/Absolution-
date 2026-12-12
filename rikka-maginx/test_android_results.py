#!/usr/bin/env python3
import tempfile
import unittest
from pathlib import Path
from check_android_test_results import verify


class ReportTests(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory()
        self.addCleanup(self.tmp.cleanup)
        self.dir = Path(self.tmp.name)
        self.report = self.dir / 'result.xml'

    def write(self, case):
        self.report.write_text('<testsuite>' + case + '</testsuite>')

    def case(self, inside=''):
        return ('<testcase classname="me.rerere.rikkahub.ui.pages.chat.MaginWelcomeTest" '
                'name="starterSetsDraftButNeverOverwritesOrSends">' + inside + '</testcase>')

    def test_pass(self):
        self.write(self.case())
        verify(self.dir)

    def test_missing_skipped_failed_and_duplicate_fail(self):
        for xml in ('', self.case('<skipped/>'), self.case('<failure/>'), self.case() * 2):
            with self.subTest(xml=xml):
                self.write(xml)
                with self.assertRaises(ValueError):
                    verify(self.dir)


if __name__ == '__main__':
    unittest.main()
