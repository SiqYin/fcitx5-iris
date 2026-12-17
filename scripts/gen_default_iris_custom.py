# -*- coding: utf-8 -*-
"""生成默认状态的 wugniu_suwu.custom.yaml，供 CI 预编译 Rime 词典时与 App 默认设置对齐。"""
import pathlib
import sys


DEFAULT_CUSTOM = """# 小鸢吴语输入法Android版：本文件由 App 根据设置自动生成，请勿手工修改
patch:
  speller/algebra:
    - 'xform/^([bcdfghjklpqstvwxyz])$/$1_/'
    - 'xform/\\d//'
    - 'derive/q/h/'
    - 'derive/gni(?=[nqh]|\\d|\\b)/nyi/'
    - 'derive/gni(?=[aoue])/ny/'
    - 'derive/er/r/'
    - 'derive/ts(h?)i/c$1i/'
    - 'derive/^(s|z)i/$1hi/'
    - 'derive/uoe/oe/'
    - 'derive/woe/ghoe/'
    - 'derive/(?<=[yi])eu/oe/'
    - 'derive/aon/an/'
    - 'derive/an/aon/'
    - 'derive/ieu/eu/'
    - 'derive/(?<=[szhl])iu/i/'
    - 'derive/mu/mo/'
    - 'derive/ueq/oq/'
    - 'derive/weq/ghoq/'
    - 'derive/u/ou/'
    - 'derive/wu/ghou/'
    - 'derive/ae(?=q|h)/a/'
    - 'derive/(?<=[szh])yu/y/'
    - 'abbrev/^([a-z]).+$/$1/'
    - 'abbrev/^([pmtnlszckg]h|gn|ng|tsh?|dz).+$/$1/'
    - 'derive/uen/un/'
    - 'derive/^(c|j|gn|[csz]h)i(?=[aoue])/$1/'
    - 'derive/^(.+)([iu])([aeou])([euonqh])$/$1$3$2$4/'
    - 'derive/oe/eo/'
  translator/spelling_hints: 1
  switches/@3/reset: 1
"""


def main() -> None:
    if len(sys.argv) != 2:
        raise SystemExit("Usage: gen_default_iris_custom.py <output_path>")
    out = pathlib.Path(sys.argv[1])
    out.parent.mkdir(parents=True, exist_ok=True)
    out.write_text(DEFAULT_CUSTOM, encoding="utf-8", newline="\n")
    print(f"Generated default custom yaml: {out}")


if __name__ == "__main__":
    main()
