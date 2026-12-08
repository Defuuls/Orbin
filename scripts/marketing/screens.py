from icons import icon

IOS_ST = ('<svg width="70" height="13" viewBox="0 0 70 13" fill="currentColor" aria-hidden="true">'
  '<rect x="0" y="8" width="3" height="5" rx="1"/><rect x="4.5" y="6" width="3" height="7" rx="1"/><rect x="9" y="3.5" width="3" height="9.5" rx="1"/><rect x="13.5" y="1" width="3" height="12" rx="1"/>'
  '<path d="M25 4.2a10 10 0 0 1 13 0l-1.6 1.8a7.6 7.6 0 0 0-9.8 0z"/><path d="M27.6 7a6 6 0 0 1 7.8 0l-1.6 1.8a3.6 3.6 0 0 0-4.6 0z"/><circle cx="31.5" cy="11" r="1.5"/>'
  '<rect x="44" y="1" width="22" height="11" rx="3" fill="none" stroke="currentColor" stroke-opacity=".45"/><rect x="45.5" y="2.5" width="19" height="8" rx="1.8"/><path d="M67.5 4.8v3.4a1.8 1.8 0 0 0 0-3.4z" fill-opacity=".45"/></svg>')
AND_ST = ('<svg width="62" height="14" viewBox="0 0 62 14" fill="currentColor" aria-hidden="true">'
  '<path d="M2 10.5a12 12 0 0 1 15 0L9.5 14z" transform="translate(0 -2)"/>'
  '<path d="M22 12L32 1v11z"/>'
  '<rect x="42" y="2" width="14" height="10" rx="2.5" fill="none" stroke="currentColor" stroke-width="1.2"/><rect x="44" y="4" width="10" height="6" rx="1"/><rect x="56.5" y="5" width="1.6" height="4" rx=".8"/></svg>')

def sysbar(platform):
    st = IOS_ST if platform == "ios" else AND_ST
    return f'<div class="sys"><span class="time">9:41</span><span class="st">{st}</span><div class="island"></div></div><div class="sysbar"></div>'

def phone(inner, theme, platform, extra_cls=""):
    return (f'<div class="cell {platform if platform=="and" else "ios"}"><div class="frame"><div class="phone {theme} {extra_cls}">'
            f'{inner}{sysbar(platform)}</div></div>')

def cell(inner, label, theme, platform, num=None, extra_cls=""):
    n = f'<span class="num">{num}</span>' if num else ''
    return phone(inner, theme, platform, extra_cls) + f'<div class="lbl">{n}{label}</div></div>'

def topbar(title, left=None, right=(), center=False):
    l = f'<div class="ib">{icon(left)}</div>' if left else ''
    r = ''.join(f'<div class="ib{" mut" if m else ""}">{icon(n)}</div>' for n, m in right)
    t = f'<div class="t{" ctr" if center else ""}">{title}</div>'
    if center and not left:
        l = '<div class="ib"></div>'
    return f'<div class="top">{l}{t}{r}</div>'

def tabs(items, layout=None):
    s = ''.join(f'<span class="{"on" if on else ""}">{t}</span>' for t, on in items)
    lay = f'<span class="sp"></span><span class="lay">{layout}{icon("chev_d","s16")}</span>' if layout else ''
    return f'<div class="tabs">{s}{lay}</div>'

def nav(active, platform="ios"):
    items = [("home","Home"),("boards","Boards"),("library","Library"),("settings","Settings")]
    s = ''.join(f'<div class="tab{" on" if k==active else ""}"><div class="iw">{icon(k)}</div>{t}</div>' for k,t in items)
    return f'<div class="nav">{s}</div>'

def share_icon(platform):
    return "share_ios" if platform == "ios" else "share_and"

P = ["p1","p2","p4","p3","p6","p5","p7"]

def badge(kind):
    if kind == "video":
        return f'<span class="badge">{icon("play")}0:24</span>'
    if kind == "gif":
        return '<span class="badge">GIF</span>'
    return ''

def spoiler(label="SPOILER", cls="th spoil"):
    return f'<div class="{cls}">{icon("spoiler","s16")}{label}</div>'

# ---------------- 1 Feed list ----------------
FEED = [
 ("p1","/wsg/","2h","Example thread title that wraps onto a second line to show the clamp","142 replies","38 files","+12 new","video"),
 ("p2","/g/","5h","日本語のタイトル例 and mixed text","87 replies","14 files",None,None),
 ("spoil","/a/","6h","Spoiler thread: the cover is drawn without the image until you tap","53 replies","9 files","+3 new",None),
 ("p3","/wsg/","8h","Short example title","211 replies","64 files",None,"gif"),
 ("p4","/v/","9h","Another example thread with a longer subject line that gets clamped","1.2k replies","120 files","+40 new",None),
 ("p5","/g/","11h","Example title seven","19 replies","2 files",None,None),
 ("p6","/wsg/","12h","Example title eight","44 replies","12 files",None,"video"),
 ("p7","/a/","14h","Example title nine","8 replies","1 file",None,None),
]

def frow(r):
    pic,b,t,title,rep,files,new,kind = r
    th = spoiler() if pic=="spoil" else f'<div class="th {pic}">{badge(kind)}</div>'
    nw = f'<span class="new">{new}</span>' if new else ''
    return (f'<div class="frow">{th}<div class="tx"><div class="m"><span class="bd">{b}</span><span>{t}</span></div>'
            f'<div class="tt">{title}</div><div class="m"><span>{rep}</span><span>{files}</span>{nw}</div></div></div>')

def feed_list(platform):
    return (topbar("Home", right=[("search",False),("layout",True)])
      + tabs([("Recent",True),("Most replies",False),("Most media",False)], layout="List")
      + '<div class="content c2 bnav">' + ''.join(frow(r) for r in FEED) + '</div>'
      + nav("home", platform))

# ---------------- 2 Feed grid ----------------
GRID = [
 ("p1","Example thread title 1","30 replies","video"),
 ("p2","Example thread 2","37 replies",None),
 ("spoil","Spoiler thread","44 replies",None),
 ("p3","Example thread 4 with a longer title that wraps","51 replies","gif"),
 ("p6","Example thread 5","58 replies","video"),
 ("p5","Example thread 6","65 replies",None),
]
def feed_grid(platform):
    cells = ''
    for pic,title,rep,kind in GRID:
        img = spoiler(cls="spoil pic") if pic=="spoil" else f'<div class="pic {pic}">{badge(kind)}</div>'
        cells += f'<div class="gc">{img}<div class="tt">{title}</div><div class="m"><span>{rep}</span></div></div>'
    return (topbar("/wsg/", left="back", right=[("search",False),("layout",True)])
      + tabs([("Recent",True),("Most replies",False),("Most media",False)], layout="Grid")
      + f'<div class="content c2 bnav"><div class="gfeed">{cells}</div></div>'
      + nav("boards", platform))

# ---------------- 3 Thread ----------------
def thread(platform, with_nav=True, title='/wsg/ thread'):
    op = ('<div class="p"><div class="ph"><span class="op">OP</span><span>Anonymous</span><span>No.48213</span><span class="r">2h</span></div>'
          '<div class="wrap"><div class="th p1"></div><div class="bdy">Example opening post. Quote links, <span class="green">&gt;greentext</span> and spoilers render here, with text wrapping beside the image.</div></div></div>')
    r1 = '<div class="p"><div class="ph"><span>Anonymous</span><span>No.48219</span><span class="r">1h</span></div><div class="bdy"><span class="ql">&gt;&gt;48213</span> Example reply at body size.</div></div>'
    r2 = '<div class="p d1"><div class="ph"><span>Anonymous</span><span>No.48230</span><span class="r">58m</span></div><div class="bdy"><span class="ql">&gt;&gt;48219</span> Nested reply with a thin depth line.</div></div>'
    nl = '<div class="newline">12 new since your last visit</div>'
    r3 = '<div class="p d2 isnew"><div class="ph"><span class="nw">NEW</span><span>Anonymous</span><span>No.48244</span><span class="r">4m</span></div><div class="bdy">Depth 2, marked new with the label and a thin edge.</div></div>'
    r4 = ('<div class="p isnew"><div class="ph"><span class="nw">NEW</span><span>Anonymous</span><span>No.48251</span><span class="r">1m</span></div>'
          f'<div class="wrap"><div class="th p3" style="width:64px;height:64px">{badge("video")}</div><div class="bdy">A new reply with a video thumbnail beside the text.</div></div></div>')
    r5 = '<div class="p isnew"><div class="ph"><span class="nw">NEW</span><span>Anonymous</span><span>No.48255</span><span class="r">now</span></div><div class="bdy"><span class="ql">&gt;&gt;48251</span> Another short example reply.</div></div>'
    r6 = '<div class="p"><div class="ph"><span>Anonymous</span><span>No.48260</span><span class="r">now</span></div><div class="wrap"><div class="th spoil" style="width:64px;height:64px">SPOILER</div><div class="bdy">Spoiler file: patterned cover, nothing is requested until tapped.</div></div></div>'
    cb = 'bnav' if with_nav else 'bsafe'
    jb = 'calc(var(--nav-h) + var(--bot-inset) + 16px)' if with_nav else 'calc(var(--bot-inset) + 16px)'
    return (topbar(title, left="back" if with_nav else None, right=[("star",False),("more",True)])
      + f'<div class="content c1 {cb}">' + op+r1+r2+nl+r3+r4+r5+r6 + '</div>'
      + f'<div class="jump" style="bottom:{jb}">{icon("down","s16")}12 new</div>'
      + (nav("home", platform) if with_nav else ''))

# ---------------- 4 Image viewer (HUD A, always dark) ----------------
STRIP = ["p1","p2","p6","p3","p4","p5","p1","p2","p6"]
def filmstrip(on=2):
    return '<div class="strip">' + ''.join(f'<i class="{p}{" on" if k==on else ""}"></i>' for k,p in enumerate(STRIP)) + '</div>'

def vtop(count="3 / 38"):
    return f'<div class="vwtop"><div class="ib">{icon("close")}</div><div class="c">{count}</div><div class="ib">{icon("more")}</div></div>'

def viewer_actions(platform):
    acts = [("save","Save"),(share_icon(platform),"Share"),("post","Go to post"),("copy","Copy link")]
    return '<div class="acts">' + ''.join(f'<div class="act">{icon(n)}{t}</div>' for n,t in acts) + '</div>'

def image_viewer(platform):
    return ('<div class="pic" style="position:absolute;left:0;right:0;top:50%;transform:translateY(-58%);aspect-ratio:4/3;background:linear-gradient(135deg,#3b2a7a,#1b4f7a 55%,#0f7a8a)"></div>'
      + vtop()
      + '<div class="zoom" style="top:calc(var(--top-inset) + 56px)">1.0×</div>'
      + '<div class="vinfo"><div class="fn">example_file_03.jpg</div><div class="fm">1920 × 1080 · 412 KB · No.48219</div>'
      + viewer_actions(platform) + filmstrip(2) + '</div>')

# ---------------- 5 Video player (HUD A, always dark) ----------------
def video_player(platform):
    ctl = (f'<div class="vctl"><div class="c">{icon("mute")}Sound</div><div class="c txt">1×</div>'
           f'<div class="c play">{icon("pause")}</div><div class="c">{icon("loop")}Loop</div><div class="c">{icon("save")}Save</div></div>')
    return ('<div class="pic" style="position:absolute;left:0;right:0;top:50%;transform:translateY(-62%);aspect-ratio:16/9;background:linear-gradient(160deg,#5a2f8f,#2a1f60)"></div>'
      + vtop("7 / 38")
      + '<div class="vinfo"><div class="fn">example_clip_07.webm</div><div class="fm">1280 × 720 · 3.1 MB · No.48230</div>'
      + '<div class="scrub"><div class="buf" style="width:64%"></div><div class="pl" style="width:38%"></div><div class="k" style="left:38%"></div></div>'
      + '<div class="tm"><span>0:09</span><span>0:24</span></div>' + ctl + '</div>')

# ---------------- 6 Boards ----------------
def brow(code, name, site, fav):
    st = icon("starfill","s20") if fav else icon("star","s20")
    return (f'<div class="lrow"><div class="lead">{code}</div><div class="tx"><div class="lt">{name}</div><div class="ls">{site}</div></div>'
            f'<div class="ib star{" off" if not fav else ""}" style="margin-right:-12px">{st}</div></div>')

def boards(platform):
    return (topbar("Boards", right=[("search",False)])
      + f'<div class="field" style="position:absolute;left:0;right:0;top:calc(var(--top-inset) + var(--topbar));margin:4px 16px">{icon("boards","s20")}<span>Jump to a board: type a code</span></div>'
      + '<div class="content bnav" style="top:calc(var(--top-inset) + var(--topbar) + 52px)">'
      + '<div class="gsec" style="padding-top:12px">Favourites</div>'
      + brow("/wsg/","Example board","4chan",True) + brow("/g/","Example board","4chan",True)
      + '<div class="gsec">4chan</div>'
      + brow("/a/","Example board","Anime and manga",False) + brow("/v/","Example board","Video games",True) + brow("/tg/","Example board","Trad. games",False)
      + '<div class="gsec">boards.example.org · added site</div>'
      + brow("/b/","Example board","Random",False) + brow("/diy/","Example board","Do it yourself",False)
      + '</div>' + nav("boards", platform))

# ---------------- 7 Search ----------------
def search(platform):
    res = [
      ("p2","/g/","3h","Example search result for the query","64 replies","12 files",None,None),
      ("p5","/wsg/","6h","Another example result with a longer title that wraps","120 replies","30 files","+4 new",None),
      ("spoil","/a/","9h","Spoiler result: no thumbnail is requested","21 replies","3 files",None,None),
      ("p3","/v/","1d","Example result four","9 replies","2 files",None,"video"),
    ]
    return (topbar("Search", left="back")
      + f'<div class="field" style="position:absolute;left:0;right:0;top:calc(var(--top-inset) + var(--topbar));margin:4px 16px;box-shadow:inset 0 0 0 1.5px var(--vi)">{icon("search","s20")}<span class="val">example</span><span style="margin-left:auto;display:flex">{icon("close","s16")}</span></div>'
      + '<div class="tabs" style="top:calc(var(--top-inset) + var(--topbar) + 52px)"><span class="on">Results</span><span>Saved searches</span><span>History</span></div>'
      + '<div class="content bsafe" style="top:calc(var(--top-inset) + var(--topbar) + 92px)">'
      + ''.join(frow(r) for r in res)
      + '<div class="gsec">Saved searches</div>'
      + f'<div class="lrow">{icon("bookmark","s20","star")}<div class="tx"><div class="lt">example saved search</div></div><div class="ch" style="color:var(--t2)">{icon("chev_r","s20")}</div></div>'
      + f'<div class="lrow">{icon("bookmark","s20","star")}<div class="tx"><div class="lt">another saved search</div></div><div class="ch" style="color:var(--t2)">{icon("chev_r","s20")}</div></div>'
      + '</div>')

# ---------------- 8 Library ----------------
def library(platform):
    rows = [
      ("p1","/wsg/","Watched","Example watched thread","+12 new","142 replies"),
      ("p4","/v/","Saved","Example saved thread",None,"88 replies"),
      ("p6","/g/","Watched","日本語のタイトル例","+3 new","37 replies"),
      ("p2","/a/","Saved","Example saved thread two",None,"15 replies"),
      ("p5","/wsg/","Watched","Example watched thread three",None,"210 replies"),
    ]
    s = ''
    for pic,b,kind,title,new,rep in rows:
        nw = f'<span class="new">{new}</span>' if new else ''
        s += (f'<div class="frow"><div class="th {pic}"></div><div class="tx"><div class="m"><span class="bd">{b}</span><span>{kind}</span></div>'
              f'<div class="tt">{title}</div><div class="m"><span>{rep}</span>{nw}</div></div></div>')
    return (topbar("Library", right=[("search",False),("more",True)])
      + tabs([("Watched",True),("Saved",False),("History",False),("Downloads",False)])
      + f'<div class="content c2 bnav">{s}</div>' + nav("library", platform))

# ---------------- 9 Settings root (style A grouped list + search) ----------------
def srow(ic, a, b=None, value=None, chev=True, toggle=None):
    bb = f'<div class="b">{b}</div>' if b else ''
    v = f'<div class="v">{value}</div>' if value else ''
    if toggle is not None:
        right = f'<div class="sw{" on" if toggle else ""}"></div>'
    else:
        right = f'<div class="ch">{icon("chev_r","s20")}</div>' if chev else ''
    return f'<div class="srow2"><div class="ico">{icon(ic,"s20")}</div><div class="tx"><div class="a">{a}</div>{bb}</div>{v}{right}</div>'

def settings_root(platform):
    return (topbar("Settings")
      + f'<div class="content c1 bnav">'
      + f'<div class="sfield">{icon("search","s20")}<span>Search settings</span></div>'
      + '<div class="gsec">General</div>'
      + srow("palette","Appearance","Theme, text size, layout")
      + srow("play","Media and playback","Autoplay, sound, preloading, viewer HUD")
      + srow("text","Reading","Threads, replies, swipes")
      + srow("globe","Your sites","3 added")
      + '<div class="gsec">Safety</div>'
      + srow("lock","Privacy and safety","App lock, encrypted DNS, history")
      + '<div class="gsec">Device</div>'
      + srow("database","Data and storage","Caches, backup and restore")
      + ('' if platform == "ios" else srow("retry","Updates","Up to date"))
      + srow("info","About","Version, licences")
      + '</div>' + nav("settings", platform))

# ---------------- 10 Your sites ----------------
def site_row(host, detail, right=None, tag=None):
    tg = f'<span class="tag warn">{tag}</span>' if tag else ''
    rt = right if right is not None else f'<div class="ib" style="margin-right:-12px;color:var(--t2)">{icon("more","s20")}</div>'
    return f'<div class="lrow"><div class="lead">{icon("site","s16")}</div><div class="tx"><div class="lt">{host} {tg}</div><div class="ls">{detail}</div></div>{rt}</div>'

def your_sites(platform):
    add_again = '<div class="obtn" style="height:32px;padding:0 12px">Add again</div>'
    return (topbar("Your sites", left="back")
      + '<div class="content c1 bsafe">'
      + '<div class="gsec" style="padding-top:12px">Add a site</div>'
      + f'<div class="addr"><div class="in">example.net</div><div class="pbtn">Add</div></div>'
      + '<div class="note">Orbin looks at the site to find out how to read it. The sites you add stay on this device and aren\'t included in backups or iCloud.</div>'
      + f'<div class="msg">{icon("alert","s20","err")}<span>This site asks for a browser check, so Orbin can\'t read it.</span></div>'
      + '<div class="gsec">Added sites</div>'
      + site_row("boards.example.org","vichan")
      + site_row("archive.example.net","LynxChan")
      + site_row("old.example.net","Engine not in this build",tag="Unreadable")
      + '<div class="gsec">Removed sites</div>'
      + site_row("gone.example.org","Saved threads kept",right=add_again)
      + '<div class="note">Your saved threads from these sites are kept. Add a site again to open them.</div>'
      + '</div>')

# ================= SET 3: first run, lock, states, overlays =================
def appicon(px, r=22):
    return f'<img class="appicon" src="orbin-app-icon.png" width="{px}" height="{px}" style="border-radius:{r}%">'

def launch(platform):
    return (f'<div style="position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:16px">'
            f'{appicon(112 if platform=="ios" else 96, 50 if platform=="and" else 22)}</div>'
            f'<div style="position:absolute;left:0;right:0;bottom:calc(var(--bot-inset) + 32px);text-align:center;font-size:13px;color:var(--t2);font-weight:600;letter-spacing:.4px">Orbin</div>')

def first_run(platform):
    card = (f'<div style="margin:16px;padding:16px;border-radius:12px;background:var(--sf);box-shadow:inset 0 0 0 1px var(--line)">'
            f'<div style="font-size:15px;line-height:20px;font-weight:700">Make it yours</div>'
            f'<div style="font-size:13px;line-height:18px;color:var(--t2);margin-top:4px">Pick a theme and your privacy choices. You can change them any time in Settings.</div>'
            f'<div style="display:flex;gap:8px;margin-top:12px"><div class="obtn">Theme</div><div class="obtn">Privacy</div><div style="margin-left:auto" class="tbtn">Not now</div></div></div>')
    return (topbar("Home", right=[("search",False),("layout",True)])
      + '<div class="content c1 bnav">' + card
      + '<div class="state" style="position:relative;left:auto;right:auto;top:auto;transform:none;margin-top:72px;padding:0 32px">'
      + f'<div class="si">{icon("boards")}</div><h3>Your Home is empty</h3><p>Choose the boards you want here. Home fills as you follow or star boards.</p>'
      + '<div class="pbtn">Choose boards</div></div></div>'
      + nav("home", platform))

def app_lock(platform):
    bio = "Unlock with Face ID" if platform=="ios" else "Unlock with fingerprint"
    return (f'<div style="position:absolute;inset:0;display:flex;flex-direction:column;align-items:center;justify-content:center;gap:12px;padding:0 32px;text-align:center">'
            f'{appicon(72, 50 if platform=="and" else 22)}'
            f'<div style="font-size:22px;line-height:28px;font-weight:700;margin-top:12px">Orbin is locked</div>'
            f'<div style="font-size:14px;line-height:20px;color:var(--t2)">Unlock to keep reading. Previews are hidden in the app switcher.</div>'
            f'<div class="pbtn" style="margin-top:16px;height:48px;padding:0 24px">{icon("lock","s20")}{bio}</div>'
            f'<div class="tbtn" style="height:48px">Use passcode</div></div>')

def state_block(ic, title, text, btn=None, hint=None, kind="obtn"):
    b = f'<div class="{kind}">{btn}</div>' if btn else ''
    h = f'<div class="hint">{hint}</div>' if hint else ''
    return f'<div class="si">{icon(ic)}</div><h3>{title}</h3><p>{text}</p>{b}{h}'

def empty_states(platform):
    def panel(top, h, inner, last=False):
        bd = '' if last else 'border-bottom:1px solid var(--line);'
        return (f'<div style="position:absolute;left:0;right:0;top:{top}px;height:{h}px;{bd}">'
                f'<div style="position:absolute;left:16px;top:8px;font-size:11px;line-height:14px;font-weight:700;letter-spacing:.6px;color:var(--t2);text-transform:uppercase">{inner[0]}</div>'
                f'<div class="state" style="top:54%;left:32px;right:32px">{inner[1]}</div></div>')
    return (panel(var_top(platform),236,("Empty board",state_block("boards","No threads here yet","This board has nothing to show for this sort.","Refresh")))
          + panel(var_top(platform)+236,236,("No search results",state_block("search","No matches","Try another word in the boards you follow.")))
          + panel(var_top(platform)+472,236,("Empty Library",state_block("library","No saved media","Save images and videos from a thread to keep an offline copy."),True)))

def var_top(platform): return 54 if platform=="ios" else 32

def error_screen(platform):
    row = (f'<div class="msg" style="margin:0 16px 8px">{icon("alert","s20","err")}<span style="flex:1">boards.example.org didn\'t answer.</span><span class="tbtn" style="height:24px;padding:0">Try again</span></div>')
    return (topbar("Home", right=[("search",False),("layout",True)])
      + '<div class="content c1 bnav"><div style="height:8px"></div>' + row
      + '<div class="state" style="position:relative;left:auto;right:auto;top:auto;transform:none;margin-top:72px;padding:0 32px">'
      + f'<div class="si" style="color:var(--er)">{icon("alert")}</div><h3>Can\'t reach the network</h3><p>Orbin couldn\'t load your boards. Check your connection and try again.</p>'
      + '<div class="pbtn">Try again</div>'
      + '<div class="hint">If this keeps happening, your network may block encrypted DNS. See Privacy and safety.</div></div></div>'
      + nav("home", platform))

def dialog_toast(platform):
    inner = feed_list(platform)
    return (inner + '<div class="dim"></div>'
      + '<div class="dlg"><h3>Delete saved files?</h3><p>Delete 3 files from Orbin? Copies already saved to your device stay where they are.</p>'
      + '<div class="btns"><span>Cancel</span><span class="danger">Delete</span></div></div>'
      + f'<div class="toast" style="bottom:calc(var(--nav-h) + var(--bot-inset) + 16px)">{icon("check","s20")}<span>Link copied</span><span class="act">Undo</span></div>')

def layout_sheet(platform):
    def opt(ic, name, sub, on, later=False):
        chk = f'<span style="margin-left:auto;color:var(--vt)">{icon("check")}</span>' if on else ''
        return f'<div class="srow" style="height:56px">{icon(ic)}<div><div style="font-size:15px;line-height:20px">{name}</div><div style="font-size:12px;line-height:16px;color:var(--t2)">{sub}</div></div>{chk}</div>'
    return (feed_list(platform) + '<div class="dim"></div>'
      + '<div class="bsheet"><div class="grab"></div><div class="shead"><div class="st">Layout for /wsg/</div></div>'
      + opt("layout","List","Small thumbnails, most threads per screen",True)
      + opt("boards","Grid","Two columns, for media-heavy boards",False)
      + opt("play","Immersive","One thread fills the screen",False)
      + '<div style="padding:8px 16px 0;font-size:12px;line-height:16px;color:var(--t2)">Each board remembers its own layout.</div></div>')

def state_cells(T, pl):
    return [
      (launch(pl), "Launch screen", T, 1),
      (first_run(pl), "First run · empty Home", T, 2),
      (app_lock(pl), "App lock", T, 3),
      (empty_states(pl), "Empty states", T, 4),
      (error_screen(pl), "Error · offline, site down", T, 5),
      (dialog_toast(pl), "Dialog and toast", T, 6),
      (layout_sheet(pl), "Bottom sheet · layout menu", T, 7),
    ]
