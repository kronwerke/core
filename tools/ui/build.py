#!/usr/bin/env python3
"""Paints the design of the new Kronwerke menus: the journal as a book, and the Kronwerke menu in
two directions (A: a switch cabinet of the works, B: one book for everything), each page at GUI
scale 3 in a 1920x1080 window over the world, one at the smallest GUI the screens get, the
motion that matters most for each, and the sheets of the parts they are made of.

    build.py [OUT]           everything into OUT (default: $KW_HOME/renders/menue-neu)
    build.py OUT --no-motion the pictures and sheets only (the clips take a few minutes)

Inputs that are not painted here (see sources.py): the vanilla client jar (KW_CLIENT_JAR) for
the game's font and the default skins, the item icons Core's probe exported (KW_ICONS), the
villagers' npc folder (KW_NPC), the pack (KW_PACK) for its own item textures, and a picture of
the world (KW_WORLD_PICTURE). Nothing here goes into the mod yet; the sprites it writes are the
ones the screens would load.
"""
import os
import sys

HERE = os.path.dirname(os.path.abspath(__file__))
sys.path.insert(0, HERE)

import bookhub as BH  # noqa: E402
import bookview as V  # noqa: E402
import data as D  # noqa: E402
import sheets  # noqa: E402
import worksview as A  # noqa: E402
from font import Font  # noqa: E402
from screen import Screen  # noqa: E402

BOOK_W, BOOK_H = 452, 262


def journal(f, kind, quest, lang, gw=640, gh=360, compact=False):
    sc = Screen(gw, gh, 3)
    W, H = (BOOK_W, BOOK_H) if not compact else (gw - 12 - 22, gh - 12)
    x, y = (gw - W - 14) // 2 if not compact else (gw - W - 22) // 2, (gh - H) // 2
    tabs = (D.KNOWN, kind, y + (16 if not compact else 12)) if kind else None
    bk = V.draw_book(sc.ui, x, y, W, H, tabs=tabs, ribbon=not compact)
    if kind:
        V.journal_spread(sc, f, sc.ui, bk, kind, quest, lang, compact=compact)
    else:
        V.journal_empty(sc, f, sc.ui, bk, lang)
    return sc.render()


def works(f, page, lang, gw=640, gh=360, compact=False):
    sc = Screen(gw, gh, 3)
    A.cabinet(sc, f, page, lang, gw, gh, compact=compact)
    return sc.render()


def book(f, chapter, lang):
    sc = Screen(640, 360, 3)
    BH.hub_book(sc, f, chapter, lang, journal=('sorceress', 'the_gate'))
    return sc.render()


def main():
    args = [a for a in sys.argv[1:] if not a.startswith('--')]
    from sources import KW
    out = args[0] if args else os.path.join(KW, 'renders', 'menue-neu')
    os.makedirs(out, exist_ok=True)
    f = Font()
    shots = []

    def save(name, im, caption):
        im.save(os.path.join(out, name), optimize=True)
        shots.append((name, caption))
        print(name)

    save('tagebuch-1-auftrag-laeuft.png', journal(f, 'sorceress', 'the_gate', 'de'), 'Tagebuch: ein Auftrag läuft')
    save('tagebuch-2-bereit-zur-abgabe.png', journal(f, 'smith', 'forge', 'de'), 'Tagebuch: bereit zur Abgabe')
    save('tagebuch-3-abgeschlossen.png', journal(f, 'sorceress', 'first_light', 'de'), 'Tagebuch: abgeschlossen')
    save('tagebuch-4-noch-niemand.png', journal(f, None, None, 'de'), 'Tagebuch: noch niemanden getroffen')
    save('tagebuch-englisch.png', journal(f, 'sorceress', 'the_gate', 'en'), 'Tagebuch auf Englisch')
    save('tagebuch-kleinstes-fenster.png', journal(f, 'sorceress', 'the_gate', 'de', 384, 240, True), 'Tagebuch im kleinsten Fenster (384x240)')
    for k, (page, name) in enumerate((('goals', 'ziele'), ('ranks', 'rangliste'), ('options', 'optionen'), ('help', 'hilfe'))):
        save('a-schaltwerk-%d-%s.png' % (k + 1, name), works(f, page, 'de'), 'A Schaltwerk: %s' % name.capitalize())
    save('a-schaltwerk-ziele-englisch.png', works(f, 'goals', 'en'), 'A Schaltwerk: Ziele auf Englisch')
    save('a-schaltwerk-kleinstes-fenster.png', works(f, 'goals', 'de', 384, 240, True), 'A Schaltwerk im kleinsten Fenster (384x240)')
    for k, (ch, name) in enumerate((('goals', 'ziele'), ('ranks', 'rangliste'), ('journal', 'tagebuch'), ('options', 'optionen'), ('help', 'hilfe'))):
        save('b-buch-%d-%s.png' % (k + 1, name), book(f, ch, 'de'), 'B Buch: %s' % name.capitalize())
    save('b-buch-ziele-englisch.png', book(f, 'goals', 'en'), 'B Buch: Ziele auf Englisch')
    sheets.write(sheets.works_parts(), os.path.join(out, 'bauteile-a'), os.path.join(out, 'bauteile-a-schaltwerk.png'), 'Richtung A, Schaltwerk: die Bauteile', f)
    sheets.write(sheets.book_parts(), os.path.join(out, 'bauteile-b'), os.path.join(out, 'bauteile-b-buch.png'), 'Tagebuch und Richtung B, Buch: die Bauteile', f)
    print('sheets')
    if '--no-motion' not in sys.argv:
        import motion as M
        fa = M.works_frames(f)
        M.write(fa, os.path.join(out, 'a-bewegung-hebel-und-messwerk.mp4'), os.path.join(out, 'a-bewegung-hebel-und-messwerk.gif'),
                os.path.join(out, 'a-bewegung-standbilder.png'), [0, 4, 25, 29, 33, 40],
                ['1  Das Messwerk läuft: Zahnrad, Dampf, Zeiger', '2  ein Zahn weiter', '3  der Hebel Rangliste wird gezogen',
                 '4  das Rolltor fällt', '5  und steigt über der neuen Seite', '6  die Rangliste'],
                closeups=[(list(range(0, 8)), (206, 62, 272, 122), 'Nah: das laufende Messwerk, acht Bilder (ein Zahn), 6x vergrößert'),
                          ([23, 24, 25, 27], (212, 50, 368, 82), 'Nah: die Hebel Ziele und Rangliste beim Umlegen, 6x vergrößert')])
        fb = M.book_frames(f)
        M.write(fb, os.path.join(out, 'b-bewegung-umblaettern.mp4'), os.path.join(out, 'b-bewegung-umblaettern.gif'),
                os.path.join(out, 'b-bewegung-standbilder.png'), [0, 12, 15, 17, 20, 30],
                ['1  Ziele aufgeschlagen', '2  die rechte Seite hebt sich', '3  sie steht auf', '4  über der Mitte: der Reiter wechselt',
                 '5  sie legt sich links ab', '6  die Rangliste'])
        print('motion')
    overview(out, shots)


def overview(out, shots):
    """All the pictures small on one sheet, with their names, to find one's way."""
    from PIL import Image
    tw, th = 640, 360
    cols = 4
    rows = (len(shots) + cols - 1) // cols
    f = Font()
    from kit import Pix
    sheet = Image.new('RGB', (cols * (tw + 16) + 16, rows * (th + 40) + 16), (24, 20, 28))
    for k, (name, cap) in enumerate(shots):
        im = Image.open(os.path.join(out, name)).resize((tw, th), Image.LANCZOS) if name else None
        x = 16 + (k % cols) * (tw + 16)
        y = 16 + (k // cols) * (th + 40)
        if im.size != (tw, th):
            im = im.resize((tw, th))
        sheet.paste(im, (x, y + 22))
        lp = Pix(tw // 2, 10)
        lp.text(f, cap, 0, 1, (242, 237, 227, 255), shadow=True)
        sheet.paste(lp.image(2), (x, y), lp.image(2))
    sheet.save(os.path.join(out, 'uebersicht.png'), optimize=True)


if __name__ == '__main__':
    main()
