"""Render Orbin marketing PNGs with the same Chromium pipeline as the design sheets.

Usage: python3 scripts/marketing/build_marketing.py

Writes build/marketing/orbin-hero-screenshot.png (1200 x 720) and
build/marketing/orbin-thread-screenshot.png (1200 x 760). Copying either
file over the approved PNGs in docs/assets/ is a manual, reviewed step.
"""
import pathlib
import shutil
import subprocess

from screens import feed_list, thread, image_viewer, phone

HERE = pathlib.Path(__file__).resolve().parent
ROOT = HERE.parents[1]
HTML_DIR = ROOT / "build" / "marketing"
CSS = (HERE / "base.css").read_text()
ICON = ROOT / "docs" / "assets" / "orbin-app-icon.png"
CHROME_TIMEOUT_SECONDS = 60

HERO_W, HERO_H = 1200, 720
THREAD_W, THREAD_H = 1200, 760

# Phone frame is 10 px padding around a 390 x 844 phone = 410 x 864.
FRAME_W, FRAME_H = 410, 864


def phone_only(inner, theme, platform):
    # phone() leaves .cell open so cell() can append a label.
    return phone(inner, theme, platform) + "</div>"


def render(html_path, png_path, w, h):
    try:
        subprocess.run(
            [
                "google-chrome",
                "--headless=new",
                "--disable-gpu",
                "--hide-scrollbars",
                "--force-device-scale-factor=1",
                f"--window-size={w},{h}",
                f"--screenshot={png_path}",
                f"file://{html_path}",
            ],
            check=True,
            capture_output=True,
            timeout=CHROME_TIMEOUT_SECONDS,
        )
    except subprocess.TimeoutExpired as error:
        raise SystemExit(
            f"Chrome timed out after {CHROME_TIMEOUT_SECONDS}s rendering {html_path} to {png_path}"
        ) from error


def write_page(name, w, h, extra_css, body_html):
    html = (
        "<!doctype html><html><head><meta charset='utf-8'>"
        f"<title>{name}</title>"
        f"<style>{CSS}\n{extra_css}</style></head>"
        f"{body_html}</html>"
    )
    HTML_DIR.mkdir(parents=True, exist_ok=True)
    shutil.copyfile(ICON, HTML_DIR / "orbin-app-icon.png")
    path = HTML_DIR / f"{name}.html"
    path.write_text(html)
    return path


HERO_CSS = f"""
html,body{{margin:0;padding:0;width:{HERO_W}px;height:{HERO_H}px;overflow:hidden;
  background:#0E0B24;color:#F3F1FF;font-family:Inter,'Noto Sans CJK JP',sans-serif;
  -webkit-font-smoothing:antialiased}}
body.pg-dark{{background:#0E0B24}}
.hero{{position:relative;width:{HERO_W}px;height:{HERO_H}px;background:#0E0B24;overflow:hidden}}
.glow{{position:absolute;left:520px;top:80px;width:620px;height:560px;pointer-events:none;
  background:radial-gradient(circle at 50% 48%,rgba(124,58,237,.26) 0%,rgba(30,24,80,.16) 38%,rgba(14,11,36,0) 70%)}}
.brand{{position:absolute;left:56px;top:210px;width:340px;z-index:2}}
.mark{{width:72px;height:72px;border-radius:16px;display:block;box-shadow:0 0 0 1px rgba(167,139,250,.18)}}
.word{{margin-top:20px;font-size:56px;line-height:60px;font-weight:700;letter-spacing:-1.2px;color:#F3F1FF}}
.tag{{margin-top:14px;font-size:18px;line-height:26px;font-weight:500;color:#B9B3D9;max-width:340px}}
.phones{{position:absolute;left:490px;top:52px;width:680px;height:640px;z-index:1;overflow:visible}}
.dev{{position:absolute;top:16px;width:{FRAME_W}px;height:{FRAME_H}px;
  transform-origin:top left;filter:drop-shadow(0 8px 10px rgba(5,4,13,.40))}}
.dev .cell{{display:block}}
.dev .lbl{{display:none}}
.dev-feed{{left:0;transform:scale(0.68);z-index:1}}
.dev-thread{{left:168px;top:0;transform:scale(0.72);z-index:3}}
.dev-viewer{{left:352px;transform:scale(0.68);z-index:2}}
"""

THREAD_CSS = f"""
html,body{{margin:0;padding:0;width:{THREAD_W}px;height:{THREAD_H}px;overflow:hidden;
  background:#0E0B24;color:#F3F1FF;font-family:Inter,'Noto Sans CJK JP',sans-serif;
  -webkit-font-smoothing:antialiased}}
body.pg-dark{{background:#0E0B24}}
.shot{{position:relative;width:{THREAD_W}px;height:{THREAD_H}px;background:#0E0B24;
  display:flex;align-items:center;justify-content:center;overflow:hidden}}
.glow{{position:absolute;left:280px;top:80px;width:640px;height:600px;pointer-events:none;
  background:radial-gradient(ellipse at 50% 50%,rgba(124,58,237,.20) 0%,rgba(14,11,36,0) 70%)}}
.stage{{position:relative;z-index:1;width:{FRAME_W * 0.80:.2f}px;height:{FRAME_H * 0.80:.2f}px}}
.stage .device-scale{{width:{FRAME_W}px;height:{FRAME_H}px;transform:scale(0.80);transform-origin:top left;
  filter:drop-shadow(0 8px 10px rgba(5,4,13,.40))}}
.stage .cell{{display:block}}
.stage .lbl{{display:none}}
"""


def build_hero():
    body = (
        "<body class='pg-dark'><div class='hero'>"
        "<div class='glow'></div>"
        "<div class='brand'>"
        "<img class='mark' src='orbin-app-icon.png' width='72' height='72' alt='Orbin'>"
        "<div class='word'>Orbin</div>"
        "<div class='tag'>A fast, quiet reader<br>for image boards</div>"
        "</div>"
        "<div class='phones'>"
        f"<div class='dev dev-feed'>{phone_only(feed_list('ios'), 'dark', 'ios')}</div>"
        f"<div class='dev dev-thread'>{phone_only(thread('ios'), 'dark', 'ios')}</div>"
        f"<div class='dev dev-viewer'>{phone_only(image_viewer('ios'), 'keepdark', 'ios')}</div>"
        "</div></div></body>"
    )
    f = write_page("orbin-hero", HERO_W, HERO_H, HERO_CSS, body)
    png = HTML_DIR / "orbin-hero-screenshot.png"
    render(f, png, HERO_W, HERO_H)
    print("rendered", png)
    return png


def build_thread():
    body = (
        "<body class='pg-dark'><div class='shot'>"
        "<div class='glow'></div>"
        "<div class='stage'><div class='device-scale'>"
        f"{phone_only(thread('ios'), 'dark', 'ios')}"
        "</div></div></div></body>"
    )
    f = write_page("orbin-thread", THREAD_W, THREAD_H, THREAD_CSS, body)
    png = HTML_DIR / "orbin-thread-screenshot.png"
    render(f, png, THREAD_W, THREAD_H)
    print("rendered", png)
    return png


if __name__ == "__main__":
    build_hero()
    build_thread()
