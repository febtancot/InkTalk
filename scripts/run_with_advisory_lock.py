#!/usr/bin/env python3
"""Run one command while holding a non-blocking, process-safe advisory lock."""

from __future__ import annotations

import fcntl
import os
import pathlib
import subprocess
import sys


def main() -> int:
    if len(sys.argv) < 3:
        print(f"usage: {sys.argv[0]} LOCK_PATH COMMAND [ARG ...]", file=sys.stderr)
        return 2

    lock_path = pathlib.Path(sys.argv[1])
    lock_path.parent.mkdir(parents=True, exist_ok=True)
    with lock_path.open("a+", encoding="utf-8") as lock_file:
        try:
            fcntl.flock(lock_file.fileno(), fcntl.LOCK_EX | fcntl.LOCK_NB)
        except BlockingIOError:
            print(f"Another librime source preparation is active: {lock_path}", file=sys.stderr)
            return 75

        lock_file.seek(0)
        lock_file.truncate()
        lock_file.write(f"{os.getpid()}\n")
        lock_file.flush()
        environment = os.environ.copy()
        environment["INKTALK_LIBRIME_LOCK_HELD"] = "1"
        # The child inherits the locked file descriptor. If this small wrapper is
        # killed independently, the build still owns the kernel lock until it exits.
        completed = subprocess.run(
            sys.argv[2:],
            env=environment,
            pass_fds=(lock_file.fileno(),),
            check=False,
        )
        return completed.returncode


if __name__ == "__main__":
    raise SystemExit(main())
