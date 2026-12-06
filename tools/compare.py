import argparse
import csv
import math
from pathlib import Path


def read_frames(path):
    with path.open(newline="", encoding="utf-8-sig") as stream:
        rows = csv.DictReader(stream)
        if "frame_ms" not in (rows.fieldnames or []):
            raise ValueError(f"{path}: missing frame_ms column")
        frames = []
        for row in rows:
            value = float(row.get("frame_ms") or "nan")
            if not math.isfinite(value) or value <= 0:
                raise ValueError(f"{path}:{rows.line_num}: invalid frame time")
            frames.append(value)
    if not frames:
        raise ValueError(f"{path}: empty frame capture")
    return sorted(frames)


def metrics(frames, threshold):
    count = len(frames)
    p99 = frames[math.ceil(count * .99) - 1]
    p999 = frames[math.ceil(count * .999) - 1]
    slow = math.ceil(count * .01)
    slowest = math.ceil(count * .001)
    stutters = sum(frame > threshold for frame in frames)
    return (count, stutters * 60_000 / math.fsum(frames), p99, p999,
            slow * 1000 / math.fsum(frames[-slow:]), slowest * 1000 / math.fsum(frames[-slowest:]))


def main():
    parser = argparse.ArgumentParser(description="Compare Halftime frame captures")
    parser.add_argument("captures", type=Path, nargs="+")
    parser.add_argument("--threshold", type=float, default=33.3)
    options = parser.parse_args()
    if not math.isfinite(options.threshold) or options.threshold <= 0:
        parser.error("threshold must be positive and finite")
    try:
        print("Capture | Frames | Stutters/min | p99 ms | p99.9 ms | 1% low FPS | 0.1% low FPS")
        for path in options.captures:
            count, rate, p99, p999, low1, low01 = metrics(read_frames(path), options.threshold)
            print(f"{path} | {count} | {rate:.2f} | {p99:.2f} | {p999:.2f} | {low1:.1f} | {low01:.1f}")
    except (OSError, ValueError) as error:
        parser.exit(1, f"{error}\n")


if __name__ == "__main__":
    main()
