"""mesh 블록 조립 미리보기와 겹친 면 검사."""
from render import render, sheet
from tiles import assemble, fights

OUT = "C:/Users/User/AppData/Local/Temp/claude/s/136629475692/scratchpad/"


def scene(w):
    import blocks
    by = {b.id: b for b in blocks.BLOCKS}
    full = {p: (i, {**by[i].defaults, **s}) if i in by else (i, s) for p, (i, s) in w.items()}
    q = []
    for pos, i, m in assemble(full, by):
        q += m.quads()
    return q


def look(name, w, yaw=35, pitch=30, **k):
    """앞면은 -z 를 보므로 180° 돌려 마주 본다."""
    return (name, scene(w), dict(yaw=yaw + 180, pitch=pitch, **k))
