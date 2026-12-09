#!/usr/bin/env python3
"""No network/device: DM outcomes must not assert unseen inbox content or misattribute notifications."""
import importlib.util
from pathlib import Path
import unittest
from unittest.mock import patch

path = Path(__file__).resolve().parent.parent / 'maginx/src/main/assets/linux/phone-mcp.py'
spec = importlib.util.spec_from_file_location('phone_mcp', path)
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)

class DmSafety(unittest.TestCase):
    def test_locked_never_reads_unrelated_notifications(self):
        with patch.object(phone, 'screen_gated', return_value=(False, True)), \
             patch.object(phone, 'sh', side_effect=AssertionError('must not read notifications')):
            result = phone.t_check_dms({'app': 'instagram'})
        self.assertTrue(result.startswith('ERROR:'))
        self.assertIn('not opened or checked', result)

    def test_failed_navigation_does_not_claim_inbox(self):
        with patch.object(phone, 'screen_gated', return_value=(False, False)), \
             patch.object(phone, 'open_app_core', return_value=(True, 'instagram')), \
             patch.object(phone, 'wait_for_text', return_value=None), \
             patch.object(phone, 'read_screen_text', return_value='Feed screen'), \
             patch.object(phone, 'tap_xy', side_effect=AssertionError('must not tap')):
            result = phone.t_check_dms({'app': 'instagram'})
        self.assertTrue(result.startswith('ERROR:'))
        self.assertIn('inbox was not verified', result)
        self.assertIn('FAIL —', result)
        self.assertNotIn('inbox opened', result)

    def test_successful_tap_still_does_not_assert_unread_state(self):
        with patch.object(phone, 'screen_gated', return_value=(False, False)), \
             patch.object(phone, 'open_app_core', return_value=(True, 'instagram')), \
             patch.object(phone, 'wait_for_text', return_value=(0, (1, 1), 'Messages')), \
             patch.object(phone, 'find_label', return_value=(0, (1, 1), 'Messages')), \
             patch.object(phone, 'tap_xy', return_value=(True, '[adb]')), \
             patch.object(phone.time, 'sleep'), \
             patch.object(phone, 'read_screen_text', return_value='Observed screen'):
            result = phone.t_check_dms({'app': 'instagram'})
        self.assertIn('unread status are NOT verified', result)
        self.assertNotIn('inbox opened', result)

    def test_failed_task_is_an_mcp_error(self):
        msg = {'id': 1, 'method': 'tools/call', 'params': {'name': 'run_task', 'arguments': {'steps': [{'action': 'bad'}]}}}
        with patch.object(phone, 'ensure', return_value=None), patch.object(phone, 'scoped_package', return_value='com.instagram.android'), \
             patch.object(phone, 'foreground_package', return_value='com.instagram.android'), patch.object(phone, 'read_screen_text', return_value='screen'):
            result = phone.handle(msg)['result']
        self.assertTrue(result['isError'])
        self.assertIn('FAIL —', result['content'][0]['text'])

if __name__ == '__main__':
    unittest.main()
