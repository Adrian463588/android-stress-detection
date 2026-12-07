"""Deterministic dynamic INT8 quantization for LibreFace 2.0 ONNX encoder."""

from __future__ import annotations

import hashlib
import json
import sys
from pathlib import Path

from onnxruntime.quantization import QuantType, quantize_dynamic


def sha256_file(path: Path) -> str:
    digest = hashlib.sha256()
    with path.open("rb") as handle:
        for chunk in iter(lambda: handle.read(1 << 20), b""):
            digest.update(chunk)
    return digest.hexdigest()


def main() -> int:
    if len(sys.argv) < 3:
        print("Usage: quantize_libreface_encoder.py <input_fp32.onnx> <output_int8.onnx>", file=sys.stderr)
        return 2
    src = Path(sys.argv[1]).resolve()
    dst = Path(sys.argv[2]).resolve()
    if not src.is_file():
        print(f"Missing FP32 encoder: {src}", file=sys.stderr)
        return 1
    dst.parent.mkdir(parents=True, exist_ok=True)
    tmp = dst.with_suffix(".tmp.onnx")
    if tmp.exists():
        tmp.unlink()
    quantize_dynamic(str(src), str(tmp), weight_type=QuantType.QUInt8)
    tmp.replace(dst)
    meta = {"bytes": dst.stat().st_size, "sha256": sha256_file(dst)}
    print(json.dumps(meta))
    return 0


if __name__ == "__main__":
    raise SystemExit(main())
