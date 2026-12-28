"""The whole game tried by touch on a phone or an emulator.

python3 tools/play.py <debug apk> <release apk> <folder for pictures> [game | release]
The game is one picture, so the debug build says to the log (tag "ppopgi") which screen is up ("screen PLAY NONE"), where its buttons are ("places 게임 시작:0.500,0.790|…", in parts of the screen),
how the run stands ("run 1 AIM grabs 4 made 20/50 out 2 tickets 0 score 20": the round, what the claw does, grabs left, made of what is asked) and what ads and shop do. The release build says nothing: there only pictures and the absence of a crash are looked at.
"game" plays the debug build only, "release" opens the release build only (the two can run at the same time on two emulators); without a word both are done.
"""
import re, subprocess, sys, threading, time
from pathlib import Path
DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else "both"; OUT.mkdir(parents=True, exist_ok=True)
APP = "com.jeiel85.ppopgi"; PKG = APP + ".debug"; lines = []; begun = time.time()

def adb(*a, raw=False, wait=120, ok=True):
    r = subprocess.run(["adb", *a], capture_output=True, timeout=wait)
    if ok and r.returncode: raise SystemExit(f"FAILED adb {' '.join(a)[:80]}: {r.stderr.decode(errors='replace')[:300]}")
    return r.stdout if raw else r.stdout.decode("utf-8", "replace")
def sh(c, **k): return adb("shell", c, **k)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); say(f"shot {name}")
def say(s): print(f"{time.time() - begun:6.1f} {s}", flush=True)
def fail(s): shot("failed"); say("FAILED " + s); print(sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp'", ok=False), [(w, b) for w, b in nodes()][:12]); print("\n".join(lines[-40:])); print("crashed:", (crashed() or [None])[0], "\n" + sh(f"dumpsys activity exit-info {PKG} | head -16; pidof {PKG}", ok=False)); raise SystemExit(1)
def nodes():
    """Words and places of what the system shows (the game itself is one picture without words)."""
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml", ok=False)
    return [(w, tuple(map(int, b))) for n in re.findall(r"<node [^>]*>", xml) for w in re.findall(r'(?:text|content-desc)="([^"]+)"', n) for b in re.findall(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)]
def middle(b): sh(f"input tap {(b[0] + b[2]) // 2} {(b[1] + b[3]) // 2}")
def clear():
    """Closes what the system lays over a game at first: the note about the full screen, and a slow emulator's "isn't responding"."""
    for _ in range(4):
        b = next((b for w, b in nodes() if w in ("Got it", "Wait", "확인", "대기")), None)
        if b is None: return
        say("closed a note of the system"); middle(b); time.sleep(1)
def listen():
    p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "ppopgi:D"], stdout=subprocess.PIPE)
    for l in p.stdout: lines.append(l.decode("utf-8", "replace").rstrip())
def last(head): return next((l for l in reversed(lines) if l.startswith(head)), "")
def until(what, test, wait=25):
    end = time.time() + wait
    while time.time() < end:
        if test(): return
        time.sleep(.1)
    fail(f"waited {wait} s for {what}; screen: {last('screen')!r}, run: {last('run')!r}")
def screen(want, wait=25): until(f"screen {want}", lambda: last("screen") == f"screen {want}", wait); time.sleep(.25)
def places(): return {n: (float(x), float(y)) for n, x, y in re.findall(r"([^|:]+):([\d.]+),([\d.]+)", last("places").removeprefix("places "))}
def touches(): return sum(l.startswith("touch ") for l in list(lines))
def press(name):
    if APP not in sh("dumpsys window | grep mCurrentFocus", ok=False): clear()
    until(f"the button {name}", lambda: name in places(), 12); x, y = places()[name]
    # (Cards slide in: a finger goes for one when it has come to rest, not for where it was a moment ago.)
    still = time.time(); end = still + 6
    while time.time() < end and time.time() - still < .7:
        time.sleep(.1); now = places().get(name, (x, y))
        if now != (x, y): x, y = now; still = time.time()
    # (The game writes down every touch it gets. While windows change places a slow emulator may give one to nobody: only then the button is pressed again.)
    for _ in range(4):
        n = touches(); sh(f"input tap {round(x * W)} {round(y * H)}"); end = time.time() + 5
        while time.time() < end:
            if touches() > n: return
            time.sleep(.05)
        say(f"no touch reached the game for {name}")
    fail(f"the game gets no touches (for the button {name})")
def run(): m = re.match(r"run (\d+) (\w+) grabs (\d+) made (\d+)/(\d+) out (\d+) tickets (\d+) score (\d+)", last("run")); return m.groups() if m else None
def phase(): return run()[1] if run() else ""
def drop(x):
    """Draws the claw to a place and lets it go; waits until the handful has been counted. (Places are parts of the screen's width.)"""
    until("the claw to be ready", lambda: phase() == "AIM", 40); left = run()[2]; sh(f"input swipe {round(W * .5)} {round(H * .55)} {round(W * x)} {round(H * .55)} 1300")
    until("the claw to go down", lambda: run()[2] != left or phase() != "AIM", 15); until("the handful to be counted", lambda: phase() in ("AIM", "CLEARED", "LOST"), 60)
def lose(then="LOST"):
    """Lets the claw down onto the wall of the chute, where there is little to take, until the round is lost. (A round that is made all the same leads through the shop.)"""
    n = 0
    while phase() != "LOST":
        if phase() == "CLEARED": screen("PLAY SHOP", 20); press("다음 판"); screen("PLAY NONE"); continue
        drop(.335); n += 1
        if n > 60: fail("a run that does not end")
    say(f"{n} drops: {last('run')}"); screen(f"PLAY {then}", 40)
def kept(name): m = re.search(rf'name="{name}">([^<]*)<', sh(f"run-as {PKG} cat shared_prefs/arcade.xml", ok=False)); return m and m[1]
def alike(a, b):
    """The same run: everything alike, and every toy the same one in its place. (They go on lying in a heap after it was read, and settle by a hair.)"""
    p, q = a.split("|"), b.split("|"); m, n = p[0].split(";"), q[0].split(";"); s, t = ([[int(v) for v in e.split(",")] for e in l[16].split("/")] for l in (m, n))
    return p[1:] == q[1:] and m[:16] + m[17:] == n[:16] + n[17:] and len(s) == len(t) and all(c[0] == d[0] and c[4] == d[4] and abs(c[1] - d[1]) < 200 and abs(c[2] - d[2]) < 200 for c, d in zip(s, t))
def crashed(): return re.search(r"FATAL EXCEPTION.*|signal \d+ \(SIG.*|ANR in com\.jeiel85.*", adb("logcat", "-d", "-b", "main,crash,system", "-t", "3000"))
def start(*extra): sh(f"am start -W -n {PKG}/{APP}.MainActivity " + " ".join(extra))

adb("logcat", "-c"); threading.Thread(target=listen, daemon=True).start()
sh("settings put secure immersive_mode_confirmations confirmed", ok=False)
# (A slow emulator's launcher likes to stop answering, and says so over the game. What happens to the game itself is read from the log: crashed().)
sh("settings put global hide_error_dialogs 1", ok=False)
# (An emulator that draws without a graphics card is slow: with fewer points the same screen goes several times as fast. A phone is left as it is.)
if "sdk" in sh("getprop ro.product.model").lower(): sh("wm size 720x1600; wm density 280"); time.sleep(3)
size = re.findall(r"(\d+)x(\d+)", sh("wm size"))[-1]; W, H = map(int, size)
adb("uninstall", PKG, ok=False); adb("install", "-r", "-g", DEBUG, wait=240); start("--ei seed 11")
screen("TITLE NONE", 60); clear(); shot("title")

def game():
    for name, over in (("정비", "GEAR"), ("과제", "GOALS"), ("인형 도감", "BOOK"), ("놀이 방법", "HOW"), ("만든 이들", "CREDITS"), ("설정", "SETTINGS")):
        press(name); screen(f"TITLE {over}"); shot(over.lower())
        if over != "SETTINGS": press("돌아가기") if over == "GEAR" else sh("input keyevent 4"); screen("TITLE NONE")
    press("소리"); until("sound off", lambda: kept("sound") == "off", 8); press("소리"); until("sound on", lambda: kept("sound") == "on", 8)
    press("기록 지우기"); screen("TITLE WIPE"); press("그만두기"); screen("TITLE SETTINGS"); sh("input keyevent 4"); screen("TITLE NONE"); say("pages and the back key work")

    press("게임 시작"); screen("PLAY NONE"); until("a run", lambda: phase() == "AIM", 40); shot("play")
    sh("input keyevent 4"); screen("PLAY PAUSE"); shot("pause"); press("계속하기"); screen("PLAY NONE")
    sh("input keyevent 3"); time.sleep(1.5); start(); until("the game to be in front again", lambda: APP in sh("dumpsys window | grep mCurrentFocus", ok=False), 20); time.sleep(2.5); screen("PLAY PAUSE", 15); press("계속하기"); screen("PLAY NONE"); say("pausing, leaving and coming back work")
    # A press on the chute lets nothing down.
    grabs = run()[2]; sh(f"input tap {round(W * .1)} {round(H * .55)}"); time.sleep(1.5); assert run()[2] == grabs and phase() == "AIM", last("run")
    # The first round, at a few places; if it is made, the shop: a part is bought if there are tickets for one.
    for x in (.5, .62, .74, .56, .8):
        if phase() in ("LOST", "CLEARED"): break
        drop(x); say(last("run"))
    shot("counted"); assert int(run()[5]) > 0, "nothing came out in five grabs: " + last("run")
    if phase() == "CLEARED":
        screen("PLAY SHOP", 20); time.sleep(.6); shot("shop"); had = int(run()[6]); part = next(n for n in places() if n.startswith("달기")); press(part); time.sleep(.8); say(f"{part}: {had} tickets before, {run()[6]} after"); assert int(run()[6]) <= had, last("run")
        sh("input keyevent 4"); screen("PLAY PAUSE"); press("계속하기"); screen("PLAY SHOP", 10); press("다음 판"); screen("PLAY NONE"); until("the next round", lambda: run()[0] == "2" and phase() == "AIM", 40); shot("round2")
    # The system closes the game: the run is still there, with every toy where it lay.
    again = 0
    if phase() == "AIM":
        time.sleep(1); was = kept("run"); assert was and was.startswith("1;"), was; again = len(lines); had = run(); sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); shot("left"); press("이어 하기"); screen("PLAY NONE")
        until("the run once more", lambda: any(l.startswith("run ") for l in lines[again:]), 40); time.sleep(2); assert alike(kept("run"), was) and run() == had, (was, kept("run"), had, run()); say("a run the system has closed goes on")
    lose(); time.sleep(.6); shot("lost")
    # Going on for an ad, if one came (that is up to the network): the test ad is watched, closed, and the run goes on.
    until("an answer of the ads", lambda: any(l.startswith("ads reward") for l in lines[again:]), 40); say(last("ads reward"))
    if "세 번 더 뽑기" in places():
        press("세 번 더 뽑기"); until("the ad", lambda: last("ads reward shown") or last("ads reward closed"), 20); say("an ad is up"); time.sleep(4); shot("ad")
        end = time.time() + 75
        while time.time() < end and not last("ads reward closed"):
            if last("ads reward earned"):
                b = next((b for w, b in nodes() if re.search("close|skip|닫기|dismiss", w, re.I)), None)
                if b: middle(b)
                else: sh("input keyevent 4")
            time.sleep(2)
        until("the ad to be closed", lambda: last("ads reward closed"), 5); say(last("ads reward closed"))
        if last("ads reward closed").endswith("true"):
            screen("PLAY NONE", 15); shot("revived"); assert run()[2] == "3", last("run"); lose("RESULT")
        else: screen("PLAY LOST", 15); press("끝내기")
    else: press("끝내기")
    screen("PLAY RESULT", 40); time.sleep(1.2); shot("result"); save = kept("save"); say(f"kept: {save}")
    # What was tried for: every goal the game told of is kept as done, and no other.
    told = {l for l in lines if l.startswith("goal ")}; goals = kept("goals"); say(f"goals {sorted(told)}: {goals}"); assert goals and goals.startswith("1;") and goals.split(";")[1].split(",").count("1") == len(told), (told, goals)
    assert not kept("run"), kept("run"); assert save and save.startswith("2;") and int(save.split(";")[1]) > 0, save
    press("다시 뽑기"); screen("PLAY NONE", 20); until("the claw to be ready", lambda: phase() == "AIM", 40); press("멈춤"); screen("PLAY PAUSE"); press("처음 화면으로"); screen("TITLE NONE"); assert "이어 하기" in places(), places(); shot("going"); press("이어 하기"); screen("PLAY NONE")
    sh(f"am force-stop {PKG}"); start(); screen("TITLE NONE", 60); until("the run to be offered", lambda: "이어 하기" in places(), 8); assert kept("save") == save, (kept("save"), save); say("a run left, gone on with, and the record after a restart are right")
    if (c := crashed()): fail(c[0])
    sh(f"am force-stop {PKG}")

def release():
    spot = places()["게임 시작"][1]; sh(f"am force-stop {PKG}"); adb("uninstall", APP, ok=False); adb("install", "-r", RELEASE, wait=240); sh(f"am start -W -n {APP}/.MainActivity"); time.sleep(9); clear(); shot("release-title")
    x, y = .5, spot; sh(f"input tap {round(x * W)} {round(y * H)}"); time.sleep(6); sh(f"input swipe {round(W * .5)} {round(H * .55)} {round(W * .7)} {round(H * .55)} 1200"); time.sleep(1.2); shot("release-play")
    a, b = ((OUT / f"release-{n}.png").stat().st_size for n in ("title", "play")); assert min(a, b) > 300_000, f"pictures of the release build are nearly empty: {a}, {b}"
    assert APP in sh("dumpsys activity activities | grep -m1 ResumedActivity"), "the release build is not in front"
    if (c := crashed()): fail(c[0])

if PART != "release": game()
if PART != "game": release()
say("everything passed")
