"""Merge AAPT2 protobuf manifests for the Cobalt integration prototype."""
import argparse
from pathlib import Path
from zipfile import ZipFile

def read_int(data, offset):
    value = 0
    shift = 0
    while True:
        byte = data[offset]
        offset += 1
        value |= (byte & 127) << shift
        if byte < 128:
            return value, offset
        shift += 7

def encode_int(value):
    data = bytearray()
    while value >= 128:
        data.append((value & 127) | 128)
        value >>= 7
    data.append(value)
    return bytes(data)

def fields(data):
    offset = 0
    while offset < len(data):
        key, offset = read_int(data, offset)
        wire = key & 7
        if wire == 0:
            value, offset = read_int(data, offset)
        elif wire == 2:
            size, offset = read_int(data, offset)
            value = data[offset:offset+size]
            offset += size
        else:
            raise ValueError(f"Unknown wire type {wire}")
        yield key >> 3, wire, value

def encode(items):
    result = bytearray()
    for number, wire, value in items:
        result.extend(encode_int(number * 8 + wire))
        if wire == 0:
            result.extend(encode_int(value))
        else:
            result.extend(encode_int(len(value)))
            result.extend(value)
    return bytes(result)

def get(data, number):
    return next((v for n, _, v in fields(data) if n == number), b'')

def element(node):
    return get(node, 1)

def name(node):
    return get(element(node), 3)

def attributes(node):
    return {(get(a,1),get(a,2)):a for n,_,a in fields(element(node)) if n == 4}

def children(node):
    return [v for n,_,v in fields(element(node)) if n == 5]

def replace(node, attributes, children):
    original = [(n,w,v) for n,w,v in fields(element(node)) if n not in (4,5)]
    original.extend((4,2,a) for a in attributes.values())
    original.extend((5,2,c) for c in children)
    return encode([(1,2,encode(original))])

android = b'http://schemas.android.com/apk/res/android'
def identify(node):
    return name(node), get(attributes(node).get((android,b'name'),b''),3)

def application(node):
    return next(c for c in children(node) if name(c) == b'application')


def merge_children(primary, secondary):
    result = list(primary)
    positions = {identify(child): i for i, child in enumerate(result) if identify(child)[1]}
    for child in secondary:
        key = identify(child)
        if key in positions:
            result[positions[key]] = child
        elif child not in result:
            result.append(child)
    return result


def merge_manifests(cobalt, mosaico):
    c_app, m_app = application(cobalt), application(mosaico)
    launcher_key = (b'activity', b'dev.cobalt.app.MainActivity')
    exported = (android, b'exported')
    private_activity = next(
        c for c in children(m_app)
        if identify(c) in (launcher_key, (b'activity', b'.YoutubeActivity'))
    )
    launcher_attrs = attributes(private_activity)
    private_exported = launcher_attrs[exported]
    process = (android, b'process')
    cobalt_process = launcher_attrs.get(process)
    cobalt_components = []
    for child in children(c_app):
        attrs = attributes(child)
        nested = children(child)
        if cobalt_process and name(child) in (b'activity', b'activity-alias', b'provider', b'receiver', b'service'):
            attrs.setdefault(process, cobalt_process)
            attrs.pop((android, b'useAppZygote'), None)
        if identify(child) == launcher_key:
            attrs[exported] = private_exported
            nested = [c for c in nested if name(c) != b'intent-filter']
        if cobalt_process or identify(child) == launcher_key:
            child = replace(child, attrs, nested)
        cobalt_components.append(child)

    if not any(identify(child) == launcher_key for child in cobalt_components):
        raise ValueError("Cobalt launcher activity is missing")

    mosaico_components = [
        c for c in children(m_app)
        if identify(c) != launcher_key and identify(c)[1] != b'.YoutubeActivity'
    ]
    app_attrs = attributes(c_app)
    app_attrs.update(attributes(m_app))
    if cobalt_process:
        app_attrs.pop((android, b'zygotePreloadName'), None)
    app = replace(c_app, app_attrs, merge_children(cobalt_components, mosaico_components))
    root = merge_children(
        [c for c in children(cobalt) if name(c) not in (b'application', b'uses-sdk')],
        [c for c in children(mosaico) if name(c) != b'application'],
    )
    return replace(cobalt, attributes(mosaico), [*root, app])



def rewrite_file_paths(table, paths):
    # ResourceTable → Package → Type → Entry → ConfigValue → Value → Item → FileReference.
    schemas = {
        'table': {2: 'package'},
        'package': {3: 'type'},
        'type': {3: 'entry'},
        'entry': {6: 'config', 8: 'config'},
        'config': {2: 'value'},
        'value': {4: 'item', 5: 'compound'},
        'item': {5: 'file'},
        'compound': {2: 'style', 4: 'array', 5: 'plural'},
        'style': {3: 'style_entry'},
        'style_entry': {4: 'item'},
        'array': {1: 'array_item'},
        'array_item': {3: 'item'},
        'plural': {1: 'plural_item'},
        'plural_item': {4: 'item'},
    }

    def rewrite(message, schema):
        if schema == 'file':
            return encode((n, w, paths.get(v, v) if n == 1 else v) for n, w, v in fields(message))
        nested = schemas[schema]
        return encode((n, w, rewrite(v, nested[n]) if n in nested else v)
                      for n, w, v in fields(message))

    return rewrite(table, 'table')


def merge_resources(cobalt, mosaico, combined):
    def resource_names(archive):
        return {name for name in archive.namelist() if name.startswith('res/') and not name.endswith('/')}

    cobalt_resources = resource_names(cobalt)
    mosaico_resources = resource_names(mosaico)
    occupied = cobalt_resources | mosaico_resources
    renamed = {}
    for original in sorted(cobalt_resources & mosaico_resources):
        candidate = f"res/mosaico_{original.removeprefix('res/').replace('/', '_')}"
        while candidate in occupied:
            candidate = 'res/mosaico_' + candidate.removeprefix('res/')
        renamed[original] = candidate
        occupied.add(candidate)

    table = rewrite_file_paths(mosaico.read('resources.pb'),
                               {old.encode(): new.encode() for old, new in renamed.items()})
    combined.writestr('AndroidManifest.xml', mosaico.read('AndroidManifest.xml'))
    combined.writestr('resources.pb', cobalt.read('resources.pb') + table)
    for archive, names, paths in (
        (cobalt, cobalt_resources, {}),
        (mosaico, mosaico_resources, renamed),
    ):
        for name in sorted(names):
            combined.writestr(paths.get(name, name), archive.read(name))

def main():
    parser = argparse.ArgumentParser(description=__doc__)
    for argument in ('cobalt', 'mosaico', 'combined', 'output'):
        parser.add_argument(argument, type=Path)
    parser.add_argument('--merge-resources', action='store_true')
    args = parser.parse_args()
    if args.output.resolve() in {args.cobalt.resolve(), args.mosaico.resolve(), args.combined.resolve()}:
        parser.error("O APK de saída deve ser diferente dos APKs de entrada.")
    if args.merge_resources and args.combined.resolve() in {args.cobalt.resolve(), args.mosaico.resolve()}:
        parser.error("O APK intermediário deve ser diferente dos APKs de entrada.")
    with ZipFile(args.cobalt) as cobalt, ZipFile(args.mosaico) as mosaico:
        if args.merge_resources:
            with ZipFile(args.combined, 'w') as combined:
                merge_resources(cobalt, mosaico, combined)
        manifest = merge_manifests(
            cobalt.read('AndroidManifest.xml'), mosaico.read('AndroidManifest.xml'))
    with ZipFile(args.combined) as original:
        original.getinfo('AndroidManifest.xml')
        with ZipFile(args.output, 'w') as output:
            for entry in original.infolist():
                payload = manifest if entry.filename == 'AndroidManifest.xml' else original.read(entry)
                output.writestr(entry, payload)


if __name__ == '__main__':
    main()
