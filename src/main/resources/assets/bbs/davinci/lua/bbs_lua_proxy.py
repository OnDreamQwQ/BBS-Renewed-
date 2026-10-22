"""Typed Resolve API proxy over Free 21.1's supported in-app Lua/file mailbox."""
import collections
import contextlib
import json
import math
import os
from pathlib import Path
import re
import threading
import time
import uuid
import weakref


def literal(value):
    if value is None:
        return "nil"
    if value is True or value is False:
        return "true" if value else "false"
    if isinstance(value, (int, float)):
        if not math.isfinite(value):
            raise ValueError("Non-finite Lua argument")
        return repr(value)
    if isinstance(value, str):
        return '"' + ''.join('\\%03d' % ord(c) if ord(c) < 32 or ord(c) == 127 else
                             '\\' + c if c in '\\"' else c for c in value) + '"'
    if isinstance(value, (list, tuple)):
        return "{" + ",".join("[%d]=%s" % (i + 1, literal(v)) for i, v in enumerate(value)) + "}"
    if isinstance(value, dict):
        return "{" + ",".join("[%s]=%s" % (literal(k), literal(v)) for k, v in value.items()) + "}"
    raise TypeError("Unsupported Lua argument: " + type(value).__name__)


class LuaError(RuntimeError):
    pass


class SessionChanged(LuaError):
    pass


class Proxy:
    def __init__(self, bridge, handle):
        self._bridge, self._handle = bridge, handle
        if handle:
            weakref.finalize(self, bridge.released.append, handle)

    def __getattr__(self, method):
        if method.startswith('_'):
            raise AttributeError(method)
        if self._handle == 0 and method.startswith('EXPORT_'):
            if not re.fullmatch(r'EXPORT_[A-Z0-9_]+', method):
                raise AttributeError(method)
            return self._bridge.request('get', target=0, key=method)
        return lambda *args: self._bridge.call(self._handle, method, args)

    def __repr__(self):
        return "<ResolveLuaObject %d>" % self._handle


class Mailbox:
    def __init__(self, directory, profiles, token, timeout=8, playing=None):
        self.directory, self.profiles = Path(directory), Path(profiles)
        self.token, self.timeout = token, timeout
        self.playing = playing
        self.directory.mkdir(parents=True, exist_ok=True)
        self.proxies = weakref.WeakValueDictionary()
        self.released = collections.deque()
        self.lock = threading.Lock()
        self.session = None
        self.client = uuid.uuid4().hex
        self.closed = False

    def _values(self, field):
        expression = re.compile(rb'\b' + field.encode('ascii') + rb'\s*=\s*"([^"\r\n]*)"')
        for path in self.profiles.rglob('Fusion.prefs'):
            try:
                yield from (match.decode('ascii') for match in expression.findall(path.read_bytes()))
            except (OSError, UnicodeError):
                continue

    def ready(self):
        prefix = self.token + ':'
        for value in self._values('Session'):
            if value.startswith(prefix):
                session = value[len(prefix):]
                if self.session is not None and self.session != session:
                    raise SessionChanged('A newer Lua menu script replaced this session')
                self.session = session
                return True
        return False

    @contextlib.contextmanager
    def _slot(self):
        with self.lock, (self.directory / 'rpc.lock').open('a+b') as stream:
            if stream.tell() == 0:
                stream.write(b'0')
                stream.flush()
            deadline = time.monotonic() + self.timeout
            while True:
                try:
                    stream.seek(0)
                    if os.name == 'nt':
                        import msvcrt
                        msvcrt.locking(stream.fileno(), msvcrt.LK_NBLCK, 1)
                    else:
                        import fcntl
                        fcntl.flock(stream.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
                    break
                except OSError:
                    if time.monotonic() >= deadline:
                        raise TimeoutError('Another BBS Lua request holds the slot')
                    time.sleep(0.01)
            try:
                yield
            finally:
                stream.seek(0)
                if os.name == 'nt':
                    import msvcrt
                    msvcrt.locking(stream.fileno(), msvcrt.LK_UNLCK, 1)
                else:
                    import fcntl
                    fcntl.flock(stream.fileno(), fcntl.LOCK_UN)

    def proxy(self, handle):
        proxy = self.proxies.get(handle)
        if proxy is None:
            proxy = Proxy(self, handle)
            self.proxies[handle] = proxy
        return proxy

    def _argument(self, value):
        if isinstance(value, Proxy):
            if value._bridge is not self:
                raise ValueError('Resolve objects belong to another bridge')
            return {'_bbs_ref': value._handle}
        if isinstance(value, dict):
            return {k: self._argument(v) for k, v in value.items()}
        if isinstance(value, (list, tuple)):
            return [self._argument(v) for v in value]
        return value

    def _decode(self, value):
        if isinstance(value, dict):
            if '_bbs_ref' in value:
                return self.proxy(value['_bbs_ref'])
            if '_bbs_seq' in value:
                return [self._decode(v) for v in value['_bbs_seq']]
            if '_bbs_map' in value:
                return {self._decode(k): self._decode(v) for k, v in value['_bbs_map']}
            return {k: self._decode(v) for k, v in value.items()}
        if isinstance(value, list):
            return [self._decode(v) for v in value]
        return value

    def request(self, op, **fields):
        if self.closed:
            raise LuaError('The Resolve Lua session has stopped')
        if self.session is None and not self.ready():
            raise ConnectionError('Start Workspace > Scripts > BBS Link Free in Resolve')
        self.ready()
        with self._slot():
            request_id = uuid.uuid4().hex
            release = list(self.released)
            self.released.clear()
            request = dict(op=op, id=request_id, session=self.session, token=self.token, client=self.client, release=release, **fields)
            temporary = self.directory / (request_id + '.tmp')
            temporary.write_text('return ' + literal(request) + '\n', encoding='utf-8')
            deadline = time.monotonic() + self.timeout
            try:
                while True:
                    try:
                        os.replace(temporary, self.directory / 'request.lua')
                        break
                    except PermissionError:
                        if time.monotonic() >= deadline:
                            raise
                        time.sleep(0.005)
                prefix = self.session + ':' + request_id + ':'
                session_check = time.monotonic()
                while time.monotonic() < deadline:
                    if time.monotonic() >= session_check:
                        self.ready()  # a newer menu invocation invalidates every old object handle
                        session_check = time.monotonic() + 0.1
                        if self.playing is not None and self.playing():
                            deadline = time.monotonic() + self.timeout
                    for value in self._values('Reply'):
                        if value.startswith(prefix):
                            reply = json.loads(bytes.fromhex(value[len(prefix):]))
                            if reply.get('session') != self.session or reply.get('id') != request_id:
                                raise LuaError('Lua response identity mismatch')
                            while True:
                                try:
                                    (self.directory / 'request.lua').unlink(missing_ok=True)
                                    break
                                except PermissionError:
                                    if time.monotonic() >= deadline:
                                        raise
                                    time.sleep(0.005)
                            if not reply.get('ok'):
                                raise LuaError(reply.get('error', 'Unknown Lua API failure'))
                            return self._decode(reply.get('value'))
                    time.sleep(0.005)
            finally:
                temporary.unlink(missing_ok=True)
            raise TimeoutError('Resolve Lua API did not answer ' + fields.get('method', op))

    def call(self, target, method, args):
        if not re.fullmatch(r'[A-Za-z][A-Za-z0-9_]*', method):
            raise ValueError('Invalid Resolve method')
        result = self.request('call', target=target, method=method, args=self._argument(args), argc=len(args),
                              map=method == 'GetMarkers')
        if target == 0 and method == 'Quit':
            self.closed = True
        return result

    def stop(self, save=False):
        if not self.closed:
            self.request('stop', save=save)
            self.closed = True

    def close(self):
        if not self.closed:
            self.request('close')
            self.closed = True
