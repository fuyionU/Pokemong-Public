"""Summarize fixed-camera green-channel shadow changes. Requires NumPy."""
import sys
from pathlib import Path

import numpy as np


def measure(path):
    n = 20 if "control" in path.stem else 120
    frames = np.fromfile(path, dtype=np.uint8).reshape(n, 259, 782, 4)
    green = frames[:, :, :, 1].astype(np.int16)
    if np.ptp(green[0]) < 80:
        raise ValueError(f"Low contrast or blank frame in {path}")
    changes = np.diff(green, axis=0)
    jumps = np.abs(changes) >= 12
    reversals = ((changes[:-1] >= 6) & (changes[1:] <= -6)) | (
        (changes[:-1] <= -6) & (changes[1:] >= 6)
    )
    rms = np.sqrt(np.square(changes, dtype=np.float32).mean())
    print(f"{path.parent.name}/{path.stem}  {n} frames  RMS {rms:.4f}  "
          f"jumps/frame {jumps.sum()/(n-1):.3f}  reversals/frame {reversals.sum()/(n-2):.3f}")


if __name__ == "__main__":
    for folder in sys.argv[1:]:
        for grade in ("classic", "blender"):
            for suffix in ("-control", ""):
                measure(Path(folder) / (grade + suffix + ".rgba"))
