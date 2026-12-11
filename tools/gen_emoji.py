#!/usr/bin/env python3
"""Make app/src/main/assets/emoji.tsv in Unicode CLDR order (the order of Android's own emoji picker).

Source: the emoji list that ships inside GTK 4 (derived from Unicode CLDR: order, names, keywords).
  gresource extract /usr/lib/x86_64-linux-gnu/libgtk-4.so.1 /org/gtk/libgtk/emoji/en.data > en.data
  python3 -I tools/gen_emoji.py en.data app/src/main/assets/emoji.tsv

Output lines: emoji <TAB> category <TAB> name and keywords. Categories:
0 smileys and people, 1 nature, 2 food, 3 places, 4 activities, 5 objects, 6 symbols, 7 flags.
Skin-tone variants are collapsed to the default (yellow) emoji.
"""
import ast
import ctypes
import sys

# first emoji of each CLDR group, in order
STARTS = [(0x1F435, 1), (0x1F347, 2), (0x1F30D, 3), (0x1F383, 4), (0x1F453, 5), (0x1F3E7, 6), (0x1F3C1, 7)]


def load(path):
    g = ctypes.CDLL('libglib-2.0.so.0')
    g.g_variant_type_new.restype = ctypes.c_void_p
    g.g_variant_new_from_data.restype = ctypes.c_void_p
    g.g_variant_new_from_data.argtypes = [ctypes.c_void_p, ctypes.c_char_p, ctypes.c_size_t, ctypes.c_int, ctypes.c_void_p, ctypes.c_void_p]
    g.g_variant_print.restype = ctypes.c_char_p
    g.g_variant_print.argtypes = [ctypes.c_void_p, ctypes.c_int]
    g.g_variant_n_children.restype = ctypes.c_size_t
    g.g_variant_n_children.argtypes = [ctypes.c_void_p]
    g.g_variant_get_child_value.restype = ctypes.c_void_p
    g.g_variant_get_child_value.argtypes = [ctypes.c_void_p, ctypes.c_size_t]
    data = open(path, 'rb').read()
    variant = g.g_variant_new_from_data(g.g_variant_type_new(b'a(aussasu)'), data, len(data), 0, None, None)
    for i in range(g.g_variant_n_children(variant)):
        text = g.g_variant_print(g.g_variant_get_child_value(variant, i), 0).decode()
        codes, name, _local, keywords, _ = ast.literal_eval(text)
        yield codes, name, keywords


def main(src, dst):
    seen = set()
    rows = []
    category = 0
    pending = dict(STARTS)
    for codes, name, keywords in load(src):
        if codes[0] in pending and category + 1 == pending[codes[0]]:
            category = pending[codes[0]]
        text = ''.join(
            '️' if c == 0 else chr(c)
            for c in codes if not 0x1F3FB <= c <= 0x1F3FF)
        if text in seen:
            continue
        seen.add(text)
        words = ' '.join(dict.fromkeys((name + ' ' + ' '.join(keywords)).lower().replace(':', ' ').replace(',', ' ').split()))
        rows.append((text, category, words))
    with open(dst, 'w', encoding='utf-8') as out:
        for text, cat, words in rows:
            out.write(f'{text}\t{cat}\t{words}\n')
    print(len(rows), 'emoji, last category', category)


if __name__ == '__main__':
    main(sys.argv[1], sys.argv[2])
