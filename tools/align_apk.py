#!/usr/bin/env python3
"""zipalign 的纯 python 兜底实现：把 APK 中 STORE(未压缩) 条目按 4 字节对齐重写。

用法：python3 tools/align_apk.py input.apk output.apk
仅在 build-tools 的 zipalign 无法通过 qemu 运行时由 build.sh 自动调用。
对齐方式与官方 `zipalign -f -p 4` 等价（对未压缩条目在 extra field 中补 padding；
不会改变压缩条目的压缩数据）。
"""
import sys
import zipfile

ALIGN = 4


def main() -> int:
    if len(sys.argv) != 3:
        print(__doc__, file=sys.stderr)
        return 2
    src, dst = sys.argv[1], sys.argv[2]
    with zipfile.ZipFile(src) as zin, open(dst, "wb") as raw:
        out = zipfile.ZipFile(raw, "w")
        for item in zin.infolist():
            data = zin.read(item.filename)
            info = zipfile.ZipInfo(item.filename, item.date_time)
            info.compress_type = item.compress_type
            info.external_attr = item.external_attr
            info.create_system = item.create_system
            if item.compress_type == zipfile.ZIP_STORED:
                # 当前本地头偏移 + 30(固定头) + 文件名长度 = 数据起始位置
                data_start = raw.tell() + 30 + len(item.filename.encode("utf-8"))
                pad = (-data_start) % ALIGN
                if pad:
                    info.extra = b"\x00" * pad
            out.writestr(info, data)
        out.close()
    print(f"aligned: {dst}")
    return 0


if __name__ == "__main__":
    sys.exit(main())
