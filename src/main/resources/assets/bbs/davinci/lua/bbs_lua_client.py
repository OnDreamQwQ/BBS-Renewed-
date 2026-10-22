"""Run the existing BBS timeline link with the Free 21.1 Lua API proxy, outside Resolve."""
import argparse
import ctypes
import json
import os
from pathlib import Path
import sys
import time

sys.path.insert(0, str(Path(__file__).resolve().parent))
from bbs_lua_proxy import Mailbox, SessionChanged


class ProcessLife:
    def __init__(self, pid):
        self.pid, self.handle = int(pid), None
        if os.name == 'nt':
            self.api = ctypes.WinDLL('kernel32', use_last_error=True)
            self.api.OpenProcess.argtypes = [ctypes.c_uint32, ctypes.c_int, ctypes.c_uint32]
            self.api.OpenProcess.restype = ctypes.c_void_p
            self.api.WaitForSingleObject.argtypes = [ctypes.c_void_p, ctypes.c_uint32]
            self.api.CloseHandle.argtypes = [ctypes.c_void_p]
            self.handle = self.api.OpenProcess(0x100000, False, self.pid)

    def alive(self):
        if os.name == 'nt':
            return bool(self.handle) and self.api.WaitForSingleObject(self.handle, 0) == 258
        try:
            os.kill(self.pid, 0)
            return True
        except ProcessLookupError:
            return False

    def close(self):
        if self.handle:
            self.api.CloseHandle(self.handle)
            self.handle = None


def main():
    parser = argparse.ArgumentParser()
    parser.add_argument('--config', type=Path, required=True)
    parser.add_argument('--parent', type=int, required=True)
    parser.add_argument('--resolve', type=int, required=True)
    args = parser.parse_args()
    config = json.loads(args.config.read_text(encoding='utf-8'))
    sys.path.insert(0, config['runtime'])
    import bbs_link

    parent, resolve = ProcessLife(args.parent), ProcessLife(args.resolve)
    stop_file = Path(config['mailbox']) / ('stop-' + config['token'])
    last = None

    def stopped():
        return stop_file.exists() or not parent.alive() or not resolve.alive()

    def playing():
        # A fresh, matching JVM heartbeat is required; a dead/hidden publisher cannot disable timeouts.
        try:
            state = json.loads((Path(config['mailbox']) / 'playback.json').read_text(encoding='utf-8'))
            return not stopped() and state.get('pid') == args.parent and state.get('playing') is True \
                and state.get('validUntil', 0) > time.time() * 1000
        except (OSError, ValueError):
            return False

    def say(message):
        print(message, flush=True)

    try:
        while not stopped():
            bridge = Mailbox(config['mailbox'], config['profiles'], config['token'], playing=playing)
            client = None
            try:
                while not bridge.ready() and not stopped():
                    if last != 'waiting':
                        say('BBS Link Free: start Workspace > Scripts > BBS Link Free in Resolve')
                        last = 'waiting'
                    time.sleep(0.25)
                if stopped():
                    break
                app = bridge.proxy(0)
                say('BBS Link Free: API ready: ' + app.GetProductName() + ' ' + app.GetVersionString())
                client = bbs_link.Client(app, int(config['port']), log=say)
                client.run(stop=stopped)
                break
            except SessionChanged as error:
                bridge.closed = True
                say('BBS Link Free: ' + str(error) + '; reconnecting')
            except (OSError, ConnectionError) as error:
                bridge.closed = True  # a persisted Session value can outlive its Lua menu loop
                message = 'BBS Link Free: ' + str(error) + '; start Workspace > Scripts > BBS Link Free'
                if message != last:
                    say(message)
                    last = message
                time.sleep(0.25)
            except bbs_link.Busy as error:
                if str(error) != last:
                    say('BBS Link Free: ' + str(error))
                    last = str(error)
                time.sleep(0.5)
            finally:
                if client is not None and stop_file.exists() and parent.alive() and not bridge.closed:
                    import bbs_viewer_options
                    bbs_viewer_options.restore(client)
                if client is not None and client.socket is not None:
                    client.socket.close()
                if bridge.session is not None and not bridge.closed and resolve.alive():
                    if stop_file.exists() and parent.alive():
                        bridge.stop(save=True)  # Java waits for this before closing its Resolve
                    else:
                        bridge.close()
    finally:
        parent.close()
        resolve.close()


if __name__ == '__main__':
    main()
