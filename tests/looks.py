"""Generate 33³ LUTs in horizontal blue-slice RGB8 order."""
from pathlib import Path
from math import log
def clamp(x): return max(0,min(x,1))
def look(name,r,g,b):
    y=.2126*r+.7152*g+.0722*b
    if name=='log': return [.09+.82*log(1+63*x**2.2,64) for x in (r,g,b)]
    sat,contrast,lift,shadow,light={
        'amber':(.92,1.06,.025,(-.04,.018,.035),(.064,.017,-.055)),
        'coast':(1.12,1.08,.012,(-.07,.025,.07),(.025,.018,-.018)),
        'portra':(.83,.96,.038,(.023,.002,.03),(.052,.006,-.036)),
        'chrome':(1.22,1.17,.01,(.005,-.013,.028),(.02,.008,-.018)),
        'jade':(.78,1.09,.02,(-.046,.045,.035),(.028,.03,-.042)),
        'silver':(0,1.24,.016,(0,0,0),(0,0,0)),
        'dusk':(.94,1.13,.024,(.032,-.025,.09),(.064,-.02,-.01))
    }[name]
    def tone(x,i):
        v=y+(x-y)*sat
        v=clamp(v+(contrast-1)*4*v*(1-v)*(v-.5))
        return lift+(1-lift)*v+((1-y)*shadow[i]+y*light[i])*4*y*(1-y)
    return [tone(x,i) for i,x in enumerate((r,g,b))]
Path("assets/looks").mkdir(parents=True,exist_ok=True)
for name in 'amber coast portra chrome jade silver dusk log'.split():
    data=bytes(round(255*clamp(x)) for g in range(33) for b in range(33) for r in range(33) for x in look(name,r/32,g/32,b/32))
    assert len(data)==107811
    file=Path('assets/looks')/(name+'.rgb')
    if file.exists():assert file.read_bytes()==data
    else:file.write_bytes(data)
    if name=='silver':assert data[::3]==data[1::3]==data[2::3]
    if name=='log':assert data[0]==23 and data[-1]==232
