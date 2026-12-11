#!/usr/bin/env python3
"""Allocate the next project Build ID (YYMMDDNNN) and persist build state.

The project root is the parent of this script's directory. The state file
is ``build-state.json`` at the project root.

Usage:
    python3 tools/allocate_build_id.py [--phase Alpha] [--version-name NAME]
                                       [--root PATH] [--json] [--dry-run]

Exit codes:
    0  success
    2  invalid or inconsistent state (stop and investigate)
    3  daily sequence exhausted
    4  lock or I/O failure
"""

from __future__ import annotations

import argparse
import contextlib
import datetime as dt
import json
import os
import sys
import tempfile

STATE_NAME = "build-state.json"
LOCK_NAME = "build-state.lock"
MAX_DAILY_SEQUENCE = 999


class StateError(Exception):
    """Raised when the state file cannot be trusted."""


@contextlib.contextmanager
def exclusive_lock(path: str):
    """Hold an exclusive lock across processes on Linux/macOS/Windows."""
    handle = open(path, "a+", encoding="utf-8")
    try:
        try:
            import fcntl

            fcntl.flock(handle.fileno(), fcntl.LOCK_EX)
            yield
            fcntl.flock(handle.fileno(), fcntl.LOCK_UN)
        except ImportError:
            import msvcrt

            handle.seek(0, os.SEEK_END)
            if handle.tell() == 0:
                handle.write("\n")
                handle.flush()
            handle.seek(0)
            msvcrt.locking(handle.fileno(), msvcrt.LK_LOCK, 1)
            try:
                yield
            finally:
                handle.seek(0)
                msvcrt.locking(handle.fileno(), msvcrt.LK_UNLCK, 1)
    finally:
        handle.close()


def load_state(path: str) -> dict:
    if not os.path.exists(path):
        return {}
    try:
        with open(path, "r", encoding="utf-8") as handle:
            data = json.load(handle)
    except (OSError, ValueError) as exc:
        raise StateError(f"cannot read {path}: {exc}") from exc
    if not isinstance(data, dict):
        raise StateError(f"{path} must contain a JSON object")
    return data


def validate_state(state: dict, today: str) -> None:
    if not state:
        return

    has_date = "date" in state
    has_sequence = "sequence" in state
    if has_date != has_sequence:
        raise StateError("state must contain both 'date' and 'sequence'")

    if not has_date:
        if "buildId" in state or "versionCode" in state:
            raise StateError("state has build metadata without 'date' and 'sequence'")
        return

    date = state["date"]
    sequence = state["sequence"]
    if not isinstance(date, str) or not isinstance(sequence, int):
        raise StateError("state must contain a string 'date' and an integer 'sequence'")
    if sequence < 0 or sequence > MAX_DAILY_SEQUENCE:
        raise StateError(f"'sequence' out of range: {sequence}")

    try:
        dt.date.fromisoformat(date)
    except ValueError as exc:
        raise StateError(f"invalid 'date' value: {date!r}") from exc

    if date > today:
        raise StateError(f"state date {date} is in the future (today is {today})")

    version_code = state.get("versionCode")
    if version_code is not None and (
        not isinstance(version_code, int) or version_code < 0
    ):
        raise StateError(f"invalid 'versionCode' value: {version_code!r}")

    stored_id = state.get("buildId")
    if not isinstance(stored_id, str):
        raise StateError("state must contain a string 'buildId'")

    expected_prefix = date[2:4] + date[5:7] + date[8:10]
    expected = f"{expected_prefix}{sequence:03d}"
    if stored_id != expected:
        raise StateError(
            f"inconsistent state: buildId {stored_id!r} does not match "
            f"date/sequence ({expected!r})"
        )


def next_values(state: dict, today: str) -> tuple[int, str, int]:
    date = state.get("date")
    sequence = 1 if date != today else int(state.get("sequence", 0)) + 1
    if sequence > MAX_DAILY_SEQUENCE:
        raise OverflowError("daily sequence exhausted")
    prefix = today[2:4] + today[5:7] + today[8:10]
    build_id = f"{prefix}{sequence:03d}"
    version_code = int(state.get("versionCode", 0)) + 1
    return sequence, build_id, version_code


def atomic_write(path: str, data: dict) -> None:
    directory = os.path.dirname(path) or "."
    fd, tmp_path = tempfile.mkstemp(prefix=".build-state-", dir=directory)
    try:
        with os.fdopen(fd, "w", encoding="utf-8") as handle:
            json.dump(data, handle, indent=2, ensure_ascii=False)
            handle.write("\n")
            handle.flush()
            os.fsync(handle.fileno())
        os.replace(tmp_path, path)
    finally:
        if os.path.exists(tmp_path):
            os.unlink(tmp_path)


def parse_args(argv: list[str]) -> argparse.Namespace:
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--root", default=None, help="project root (default: parent of tools/)")
    parser.add_argument("--phase", default=None, help="phase label, e.g. Alpha")
    parser.add_argument(
        "--version-name",
        default=None,
        help="explicit versionName; defaults to <Phase>-<BuildID>",
    )
    parser.add_argument("--json", action="store_true", help="print the full state as JSON")
    parser.add_argument("--dry-run", action="store_true", help="compute without writing")
    return parser.parse_args(argv)


def main(argv: list[str]) -> int:
    args = parse_args(argv)
    root = os.path.abspath(args.root or os.path.join(os.path.dirname(__file__), ".."))
    state_path = os.path.join(root, STATE_NAME)
    lock_path = os.path.join(root, LOCK_NAME)

    today = dt.date.today().isoformat()

    try:
        with exclusive_lock(lock_path):
            state = load_state(state_path)
            validate_state(state, today)
            sequence, build_id, version_code = next_values(state, today)

            phase = args.phase or state.get("phase") or "Alpha"
            version_name = args.version_name or f"{phase}-{build_id}"
            updated = {
                "date": today,
                "sequence": sequence,
                "buildId": build_id,
                "versionCode": version_code,
                "phase": phase,
                "versionName": version_name,
                "lastResult": "allocated",
            }
            if not args.dry_run:
                atomic_write(state_path, updated)
            output = updated
    except StateError as exc:
        print(f"allocate_build_id: {exc}", file=sys.stderr)
        return 2
    except OverflowError:
        print(
            "allocate_build_id: daily sequence exhausted (999); "
            "ask the owner before changing the format",
            file=sys.stderr,
        )
        return 3
    except OSError as exc:
        print(f"allocate_build_id: I/O error: {exc}", file=sys.stderr)
        return 4

    if args.json:
        print(json.dumps(output, indent=2, ensure_ascii=False))
    else:
        print(build_id)
    return 0


if __name__ == "__main__":
    raise SystemExit(main(sys.argv[1:]))
