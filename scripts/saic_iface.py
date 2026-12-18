#!/usr/bin/env python3
"""Writes bridge/iface/saic-radio.txt: the binder interface of the stock SAIC radio service.

The bridge (bridge/service) stands in for com.saicmotor.service.radio, so it must speak exactly the same binder
protocol as the stock service: function codes, argument order, reply format, listener message codes and the field
order of RadioBean. This script reads those from stock APKs decoded with apktool (smali), which are not part of this
repository, and writes them in a plain text form. The test BridgeFormatTest compares that file with the bridge code.

Usage: saic_iface.py OUT LABEL=DECODED_DIR [LABEL=DECODED_DIR ...]
  e.g. saic_iface.py bridge/iface/saic-radio.txt SWI68_R46=/tmp/r46 SWI68_R73=/tmp/r73 SWI133_R42=/tmp/r42
"""
import glob
import os
import re
import sys

SDK = 'com/saicmotor/sdk/radio'


def smali(root, cls):
    hits = glob.glob(os.path.join(root, 'smali*', SDK, cls + '.smali'))
    if not hits:
        sys.exit(f'{cls} not found under {root}')
    return open(hits[0], encoding='utf-8').read()


def transactions(src):
    """TRANSACTION_<name> constants of a Stub: {name: code}."""
    return {m.group(1): int(m.group(2), 16)
            for m in re.finditer(r'^\.field (?:public |private |protected )?static final TRANSACTION_(\w+):I = (0x[0-9a-f]+)', src, re.M)}


def kind(t):
    return {'V': 'V', 'Z': 'Z', 'I': 'I', 'J': 'J', 'Ljava/util/List;': 'L', f'L{SDK}/bean/RadioBean;': 'B',
            'Landroid/graphics/Bitmap;': 'M'}.get(t, 'P')


def arg(t):
    if t in ('I', 'Z', 'J'):
        return {'I': 'int', 'Z': 'bool', 'J': 'long'}[t]
    if t in (f'L{SDK}/IRadioListener;', f'L{SDK}/ITuneCallback;', f'L{SDK}/ISearchCallback;'):
        return 'binder'
    return t.rsplit('/', 1)[-1].rstrip(';')


def split(sig):
    return re.findall(r'\[*(?:[ZBCSIJFDV]|L[^;]+;)', sig)


def functions(src):
    """Method signature of each function of IRadioAppService (from the interface's abstract methods)."""
    out = {}
    for m in re.finditer(r'^\.method public abstract (\w+)\(([^)]*)\)(\S+)', src, re.M):
        out[m.group(1)] = ([arg(a) for a in split(m.group(2))], kind(m.group(3)))
    return out


def parcel(src):
    m = re.search(r'\.method public writeToParcel\(Landroid/os/Parcel;I\)V(.*?)\.end method', src, re.S)
    names = {'writeByte': 'byte', 'writeString': 'string', 'writeInt': 'int', 'writeLong': 'long',
             'writeCharArray': 'chars', 'writeTypedList': 'list', 'writeParcelable': 'parcelable'}
    return [names[c] for c in re.findall(r'Landroid/os/Parcel;->(\w+)\(', m.group(1)) if c in names]


def main():
    out, sources = sys.argv[1], [a.split('=', 1) for a in sys.argv[2:]]
    lines = [
        '# Binder interface of the stock SAIC radio service (com.saicmotor.service.radio), read from the decoded',
        '# stock APKs by scripts/saic_iface.py. Do not edit by hand; BridgeFormatTest checks the bridge against it.',
        '#',
        '# function <firmware> <code> <name>(<arguments, in read order>) <reply: V none, Z bool, I int, L typed list,',
        '#          B RadioBean, M Bitmap, P other parcelable>',
        '# listener <firmware> <code> <message>',
        '# parcel <firmware> RadioBean <writeToParcel calls, in order>',
    ]
    for label, root in sources:
        stub = transactions(smali(root, 'IRadioAppService$Stub'))
        sigs = functions(smali(root, 'IRadioAppService'))
        for name, code in sorted(stub.items(), key=lambda x: x[1]):
            args, ret = sigs[name]
            lines.append(f'function {label} {code} {name}({",".join(args)}) {ret}')
        for name, code in sorted(transactions(smali(root, 'IRadioListener$Stub')).items(), key=lambda x: x[1]):
            lines.append(f'listener {label} {code} {name}')
        for name, code in sorted(transactions(smali(root, 'ITuneCallback$Stub')).items(), key=lambda x: x[1]):
            lines.append(f'callback {label} ITuneCallback {code} {name}')
        if glob.glob(os.path.join(root, 'smali*', SDK, 'ISearchCallback$Stub.smali')):
            for name, code in sorted(transactions(smali(root, 'ISearchCallback$Stub')).items(), key=lambda x: x[1]):
                lines.append(f'callback {label} ISearchCallback {code} {name}')
        lines.append(f'parcel {label} RadioBean {" ".join(parcel(smali(root, "bean/RadioBean")))}')
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, 'w', encoding='utf-8', newline='\n') as f:
        f.write('\n'.join(lines) + '\n')


if __name__ == '__main__':
    main()
