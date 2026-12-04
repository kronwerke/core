"""The colours of the new menus. Brass, night and red are the pack's (pack: tools/menus/art/ui.py),
so the menus sit with the title and pause screen; paper, ink, leather, wood and ice are new.

Text is ink on paper wherever there is much of it: dark brown on cream reads at the game's
font size without a shadow. Light text with the game's shadow is kept for dark surfaces
(leather tabs, enamel, the night plates of the buttons).
"""
from kit import cols, hexc

# brass, light to dark, and the night of the pack's plates
BRASS = cols('#fff3c4', '#f7dc86', '#e5b451', '#b98530', '#8a5a24', '#5c3a1e')
NIGHT = cols('#3a3046', '#2d2538', '#231d2c', '#1a1522')
RED = cols('#a8404a', '#86303e', '#662536', '#4a1c2c')
DARK = hexc('#15121f')
CREAM = hexc('#f2ede3')
GEMS = cols('#f06579', '#8bb6dc', '#bb98f4')
# the stages, as the website and Core's menus colour them
STAGE = cols('#a8b596', '#e5b451', '#8bb6dc', '#bb98f4', '#f06579')

# paper: light to the shade at the fold and the edge of the stack
PAPER = cols('#f6ecd3', '#efe2c3', '#e6d4ae', '#d6bf92', '#bfa373', '#987a4e', '#6e5434')
# ink: text, a second line, faded notes, red for headings and stamps, green for what is done, blue for what is followed
INK = hexc('#33231a')
INK2 = hexc('#5a4230')
INK_FADE = hexc('#8a6c50')
INK_RED = hexc('#962f22')
INK_GREEN = hexc('#3f6a2f')
INK_BLUE = hexc('#2c5784')
# washes laid into ink frames (a bar's fill)
WASH_BRASS = cols('#f2c35a', '#d99a35', '#a8701f')
WASH_GREEN = cols('#9ccc6a', '#6fa448', '#4a7a34')
WASH_BLUE = cols('#a9cdee', '#7ba8d8', '#4f7db0')

# leather of the book, light to dark
LEATHER = cols('#93533a', '#77402b', '#5e3122', '#46241b', '#301712', '#1e0e0b')
# wood of the cabinet: walnut, light to dark
WOOD = cols('#a37650', '#83593a', '#684429', '#51331f', '#3b2417', '#271810')
# enamel plates and the dark of gauges
ENAMEL = cols('#f4efe2', '#ddd5c2', '#b8ae98')
IRON = cols('#c9cfd6', '#9aa3ae', '#6f7884', '#4b525d', '#30353e', '#1c2027')
# ice and snow of the season
ICE = cols('#ffffff', '#e4f3ff', '#b8dcf5', '#86bde6', '#5a93c8', '#3d6a9c')
SNOW = cols('#ffffff', '#eef4fb', '#d3e0ef', '#a9bbd2')
GLOW = cols('#fff8dc', '#fde9ae', '#f9c860', '#f08a3c')
