#!/usr/bin/env python3
"""Speed Lab correctness without a phone: no ADB/network calls, no real screen content."""
import importlib.util
from pathlib import Path

path = Path(__file__).resolve().parent.parent / "maginx/src/main/assets/linux/phone-mcp.py"
spec = importlib.util.spec_from_file_location("phone_mcp", path)
phone = importlib.util.module_from_spec(spec)
spec.loader.exec_module(phone)

phone.ensure = lambda: "Not connected."
phone.sh = lambda *_args, **_kwargs: (_ for _ in ()).throw(AssertionError("disconnected device was probed"))
result = phone.t_speed_test({})
assert "no valid measurement" in result and "Not connected" in result, result
assert "adb 0ms" not in result, result

phone.ensure = lambda: None
phone.sh = lambda *_args, **_kwargs: "not XML"
result = phone.t_speed_test({})
assert "no valid measurement" in result and "could not read any screen elements" in result, result

phone.sh = lambda *_args, **_kwargs: '<hierarchy><node text="" bounds="[0,0][10,10]"/></hierarchy>'
assert "no valid measurement" in phone.t_speed_test({})

phone.sh = lambda *_args, **_kwargs: '<hierarchy><node text="Example" bounds="[0,0][10,10]"/></hierarchy>'
phone.agent = lambda *_args, **_kwargs: None
result = phone.t_speed_test({})
assert "(1 elements)" in result and "no accessibility comparison" in result, result
assert "Enable Agent Service" not in result, result
assert "; cat " not in phone.DUMP_CMD and "&& cat " in phone.DUMP_CMD
print("Speed Lab disconnected, unreadable, empty and valid-screen checks passed")
