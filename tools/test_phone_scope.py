#!/usr/bin/env python3
"""App-scoping and rotation tests without accessing an actual device."""
import importlib.util
from pathlib import Path
import tempfile
import unittest
from unittest.mock import patch

path = Path(__file__).resolve().parent.parent / 'maginx/src/main/assets/linux/phone-mcp.py'
spec = importlib.util.spec_from_file_location('phone_mcp_scope', path)
p = importlib.util.module_from_spec(spec); spec.loader.exec_module(p)

class ScopeTest(unittest.TestCase):
    def setUp(self):
        self.tmp = tempfile.TemporaryDirectory(); self.addCleanup(self.tmp.cleanup)
        p.SCOPE_FILE = str(Path(self.tmp.name) / 'scope')
        Path(p.SCOPE_FILE).write_text('com.instagram.android')
        p._scope_mode = False
        p._paused_scope = None
        self.patchers = [patch.object(p, 'ensure', return_value=None), patch.object(p, 'foreground_package', return_value='com.instagram.android')]
        for m in self.patchers: m.start(); self.addCleanup(m.stop)

    def call(self, name, args=None):
        return p.handle({'id':1, 'method':'tools/call', 'params':{'name':name, 'arguments':args or {}}})['result']

    def test_no_scope_fails_closed(self):
        Path(p.SCOPE_FILE).unlink()
        with patch.object(p, 'raw_lines', side_effect=AssertionError('screen was read')):
            r = self.call('read_screen')
        self.assertTrue(r['isError']); self.assertIn('No app selected', r['content'][0]['text'])

    def test_foreground_change_stops_and_does_not_read_or_tap(self):
        with patch.object(p, 'foreground_package', return_value='com.other.app'), \
             patch.object(p, 'raw_lines', side_effect=AssertionError('screen was read')), \
             patch.object(p, 'agent', side_effect=AssertionError('action executed')):
            for name, args in [('read_screen', {}), ('tap_screen', {'x':1,'y':1}), ('type_message', {'text':'x'}), ('press_key', {'key':'home'})]:
                r = self.call(name, args)
                self.assertTrue(r['isError']); self.assertIn('paused', r['content'][0]['text'])

    def test_other_app_launch_and_deep_link_blocked(self):
        with patch.object(p, 'agent', side_effect=AssertionError('action executed')), patch.object(p, 'sh', side_effect=AssertionError('shell action')):
            r = self.call('open_app', {'app':'whatsapp'})
            self.assertTrue(r['isError']); self.assertIn('cannot launch', r['content'][0]['text'])
            r = self.call('run_task', {'steps':[{'action':'deep','uri':'https://example.com'}, {'action':'open','app':'whatsapp'}], 'continue_on_error':True})
            self.assertTrue(r['isError']); self.assertNotIn('2. open:', r['content'][0]['text'])

    def test_scope_switch_during_multi_step_stops_next_action(self):
        # The second action must not run after a focus change, even with continue_on_error.
        focus = ['com.instagram.android'] * 3 + ['com.other.app'] * 20
        with patch.object(p, 'foreground_package', side_effect=lambda: focus.pop(0) if focus else 'com.other.app'), \
             patch.object(p, 'tap_xy', side_effect=AssertionError('tap sent')):
            r = self.call('run_task', {'steps':[{'action':'wait','seconds':0}, {'action':'tap_text','label':'Send'}], 'continue_on_error':True})
        self.assertTrue(r['isError']); self.assertIn('paused', r['content'][0]['text'])

    def test_only_target_package_nonpassword_nodes_and_verified_identity(self):
        xml = '<hierarchy><node package="com.instagram.android" text="Visible" bounds="[0,0][20,20]"/><node package="com.other.app" text="Secret" bounds="[0,0][10,10]"/><node package="com.instagram.android" password="true" text="Password" bounds="[0,0][10,10]"/></hierarchy>'
        with patch.object(p, 'artemis_screen', return_value=None), patch.object(p, 'sh', return_value=xml):
            r = self.call('read_screen')
        text = r['content'][0]['text']
        self.assertFalse(r['isError']); self.assertIn('Active app: com.instagram.android', text)
        self.assertIn('Visible', text); self.assertNotIn('Secret', text); self.assertNotIn('Password', text)

    def test_focus_loss_latches_until_new_user_selection(self):
        with patch.object(p, 'foreground_package', return_value='com.other.app'):
            self.assertTrue(self.call('read_screen')['isError'])
        with patch.object(p, 'agent', side_effect=AssertionError('launch executed')):
            r = self.call('open_app', {'app':'instagram'})
        self.assertTrue(r['isError']); self.assertIn('paused', r['content'][0]['text'])
        Path(p.SCOPE_FILE).write_text('com.instagram.android\nnew-turn')
        with patch.object(p, 'raw_lines', return_value=(["[C] 'Button' (1,1)"], '[test]')):
            self.assertFalse(self.call('read_screen')['isError'])

    def test_scope_change_mid_call_cannot_retarget(self):
        def swap():
            Path(p.SCOPE_FILE).write_text('com.other.app')
            return 'com.instagram.android'
        with patch.object(p, 'foreground_package', side_effect=swap), patch.object(p, 'agent', side_effect=AssertionError('action executed')):
            r = self.call('tap_screen', {'x': 1, 'y': 1})
        self.assertTrue(r['isError']); self.assertIn('selection changed', r['content'][0]['text'])

    def test_swipes_near_screen_edges_are_blocked(self):
        with patch.object(p, 'screen_size', return_value=(1080, 2400)), patch.object(p, 'swipe_xy', side_effect=AssertionError('swipe executed')):
            r = self.call('swipe_screen', {'x1':540,'y1':0,'x2':540,'y2':600})
        self.assertTrue(r['isError']); self.assertIn('edge swipes', r['content'][0]['text'])

    def test_rotation_is_read_not_changed(self):
        def shell(script, **kwargs):
            if script == 'wm size': return 'Physical size: 1080x2400'
            if 'dumpsys input' in script: return 'SurfaceOrientation: 1'
            raise AssertionError(script)
        with patch.object(p, 'sh', side_effect=shell): self.assertEqual((2400,1080), p.screen_size())
        with patch.object(p, 'sh', side_effect=lambda s, **kw: 'Physical size: 1080x2400' if s == 'wm size' else ''):
            self.assertIsNone(p.screen_size())

    def test_home_and_external_shortcuts_cannot_leave_scope(self):
        with patch.object(p, 'agent', side_effect=AssertionError('action executed')), patch.object(p, 'sh', side_effect=AssertionError('action executed')):
            self.assertTrue(self.call('press_key', {'key':'home'})['isError'])
            self.assertTrue(self.call('google_search', {'query':'hello'})['isError'])
            self.assertTrue(self.call('read_notifications')['isError'])

if __name__ == '__main__': unittest.main()
