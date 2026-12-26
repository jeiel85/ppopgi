"""Plays the claw machine by touch on a 1080x2400 phone emulator and keeps screenshots.

python tools/play.py <debug apk> <re-signed release apk> <output folder> [play | shell]
Two parts that do not need each other (CI runs them side by side): "play" is the machine itself; "shell" is what is around it (see tools/shell.py): the title and its pages, the pause, the ads, the release build. Without a part named, both.
The machine is a picture. What it does is read from what the debug build writes to the log (tag "ppopgi"): "toys 3:41.2:7.5 ..." (kind, how far right, how high: at the start and whenever they have come to rest),
"move", "back" (called home without a try), "drop 41.3 9" (where the claw was let go, coins left), "touch 12.0", "grab 3 firm" or "grab 3 loose", "miss", "slip", "won 3 2 10" (kind, toys won, coins),
"new", "home 9", "over 2", "held", "resumed", "again", "leave".
This part opens the machine at once, with a pit of its own and without ads (--ei seed N --ez ads false).
A finger is held for a time (adb's `input swipe` on one spot). How far the claw goes in that time is measured on the first tries (an emulator may draw slowly, and the game does not run ahead of what it draws),
and the tries after that are aimed with it. What every try must be, however it comes out: see `told`.
"""
import queue, re, subprocess, sys, threading, time
from pathlib import Path

sys.path.insert(0, str(Path(__file__).parent)); import shell

DEBUG, RELEASE, OUT = sys.argv[1], sys.argv[2], Path(sys.argv[3]); PART = sys.argv[4] if len(sys.argv) > 4 else ""
PKG = "com.jeiel85.ppopgi.debug"
OUT.mkdir(parents=True, exist_ok=True)
HAPPENED = ("toys", "move", "back", "drop", "touch", "grab", "miss", "slip", "won", "new", "home", "over", "again", "held", "resumed", "leave")
FIRST, HINT, RULES = "화면을 누르고 있으면 집게가 오른쪽으로 가요", "누르고 있다가 떼면", "화면을 누르고 있는 동안"
NAMES = ["곰", "토끼", "병아리", "돼지", "개구리", "판다", "펭귄", "여우", "고래", "문어", "고양이", "사자"]
SIZE = [9.5, 7.5, 6, 7.5, 6, 8.5, 7.5, 7.5, 9.5, 8.5, 7.5, 9.5]
# (The machine's own measures, as core/Machine.kt has them.)
COINS, HOME, RIGHT, NEAR, SIDE, SPREAD, FIT, CHUTE = 10, 11.5, 89.0, 6.0, 16.0, 10.0, 7.5, 24.0

def adb(*a, raw=False, wait=240):
    # A command the emulator never answers is named at once, instead of holding the whole run until its time is up.
    try: r = subprocess.run(["adb", *a], capture_output=True, check=True, timeout=wait).stdout
    except subprocess.TimeoutExpired: print(f"FAILED adb {' '.join(a)[:90]} gave no answer in {wait} s", flush=True); raise
    return r if raw else r.decode("utf-8", "replace")
def sh(c): return adb("shell", c)
def shot(name): (OUT / f"{name}.png").write_bytes(adb("exec-out", "screencap", "-p", raw=True)); print("shot", name, flush=True)
def save(): return sh(f"run-as {PKG} cat shared_prefs/play.xml 2>/dev/null || true") if PKG.endswith(".debug") else ""

class Log:
    """What the debug build says as it happens, each word with the moment it arrived here."""
    def __init__(self):
        subprocess.run(["adb", "logcat", "-c"], check=False, timeout=60)
        self.p = subprocess.Popen(["adb", "logcat", "-v", "raw", "-s", "ppopgi:D"], stdout=subprocess.PIPE, stderr=subprocess.DEVNULL)
        self.q = queue.Queue(); self.all = []
        threading.Thread(target=self.read, daemon=True).start()
    def read(self):
        for line in self.p.stdout: self.q.put((time.time(), line.decode("utf-8", "replace").split()))
    def take(self, wait=0.0):
        """Takes in what was said since the last call; waits up to `wait` seconds for the first of it."""
        got = []
        try:
            got.append(self.q.get(timeout=wait) if wait > 0 else self.q.get_nowait())
            while True: got.append(self.q.get_nowait())
        except queue.Empty: pass
        for t, w in got:
            if w and w[0] in HAPPENED: self.all.append((t, w))
    def since(self, since): self.take(); return [w for t, w in self.all if t >= since]
    def said(self, word, since=0.0): return [w for w in self.since(since) if w[0] == word]
    def wait(self, word, seconds, since):
        """The first time `word` is said after the moment `since`, waited for up to some seconds from now; None if it is not said."""
        end = time.time() + seconds
        while True:
            x = self.said(word, since)
            if x or time.time() >= end: return x[0] if x else None
            self.take(.3)

def screen(tries=4):
    xml = sh("uiautomator dump /data/local/tmp/u.xml >/dev/null 2>&1; cat /data/local/tmp/u.xml 2>/dev/null; rm -f /data/local/tmp/u.xml")
    # Another app of the emulator that hangs puts its dialog over the machine: it is told to wait. A screen that could not be read is read again.
    m = re.search(r'text="Wait"[^>]*bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', xml)
    if m and tries: x0, y0, x1, y1 = map(int, m.groups()); sh(f"input tap {(x0 + x1) // 2} {(y0 + y1) // 2}"); time.sleep(1); return screen(tries - 1)
    if "<node" not in xml and tries: time.sleep(.3); return screen(tries - 1)
    return xml
def tap(p, rest=.15): sh(f"input tap {int(p[0])} {int(p[1])}"); time.sleep(rest)
def check(ok, what, seconds=8):
    """ok may be a function: it is then asked again for a few seconds."""
    if callable(ok):
        end = time.time() + seconds; good = ok()
        while not good and time.time() < end: time.sleep(.4); good = ok()
        ok = good
    print("ok" if ok else "FAILED", what, flush=True)
    if not ok:
        shot("failed"); xml = screen(); (OUT / "failed.xml").write_text(xml, "utf-8")
        print("on the screen:", says(xml)[:30], "| saved:", saved(), "| the log's last words:", [" ".join(w) for t, w in log.all[-25:]], flush=True)
        # (Which window had the touches, and how the screen lay: a touch that never came to the game went somewhere else.)
        print("in front:", " | ".join(l.strip() for l in sh("dumpsys window | grep -E 'mCurrentFocus|mFocusedApp|mRotation=|imeControlTarget|isReadyToDispatch'").splitlines()[:12]), flush=True)
        raise SystemExit(what)
def nodes(xml):
    out = []
    for n in re.findall(r"<node [^>]*>", xml):
        words = re.search(r'content-desc="([^"]+)"', n) or re.search(r'text="([^"]+)"', n); b = re.search(r'bounds="\[(\d+),(\d+)\]\[(\d+),(\d+)\]"', n)
        if words and b: out.append((words[1], tuple(int(v) for v in b.groups())))
    return out
def says(xml=None): return [w for w, b in nodes(xml or screen())]
def middle(b): return ((b[0] + b[2]) / 2, (b[1] + b[3]) / 2)
def find(words, xml=None, starts=False):
    b = next((b for w, b in nodes(xml or screen()) if (w.startswith(words) if starts else w == words)), None)
    return middle(b) if b else None
def named(words, xml=None, starts=False): return find(words, xml, starts) is not None
def machine(xml=None):
    """The machine as the screen tells it: the coins, the toys won, what is up, and whether it says how to play (to one who never played: "first"). None while it cannot be read."""
    xml = xml or screen(); g = {"xml": xml, "coins": None, "won": None, "panel": None, "hint": None}
    for w in says(xml):
        if x := re.fullmatch(r"동전 (\d+)개", w): g["coins"] = int(x[1])
        elif x := re.fullmatch(r"뽑은 인형 (\d+)개", w): g["won"] = int(x[1])
        elif w == "다시 하기": g["panel"] = "over"
        elif w == "계속하기": g["panel"] = "held"
        elif w.startswith(RULES): g["panel"] = "rules"
        elif w.startswith(FIRST): g["hint"] = "first"
        elif w.startswith(HINT): g["hint"] = "later"
    return g if g["coins"] is not None and g["won"] is not None else None
def saved():
    """What is written down (the debug build only), or None."""
    b = re.search(r'name="best">([^<]*)<', save()); return b[1] if b else None
def start(fresh=False, seed=7):
    """Opens the game with a pit, `fresh` with nothing written down at all (the debug build only). Gives the machine as it came up."""
    sh("input keyevent 3"); time.sleep(.6); sh(f"am force-stop {PKG}")
    if fresh: subprocess.run(["adb", "shell", f"run-as {PKG} sh -c 'rm -f shared_prefs/play.xml'"], check=True)
    sh(f"am start -W -n {PKG}/com.jeiel85.ppopgi.ui.MainActivity --ei seed {seed} --ez ads false"); began = time.time(); g = machine()
    while not g:
        if time.time() - began > 40: check(False, "the machine came up")
        time.sleep(1); g = machine()
    return g
def glass(): return (WIDE // 2, int(HIGH * .5))
def toys():
    """Where the toys lie, as the log last said: (kind, how far right, how high) of each."""
    said = log.said("toys"); return [(int(k), float(x), float(y)) for k, x, y in (w.split(":") for w in said[-1][1:])] if said else []
def pick():
    """The toy a careful player would go for: one nothing lies on, far enough from home, that the claw holds best (the same choice as the rule test makes)."""
    all = toys(); free = [t for t in all if t[1] - HOME >= NEAR + 2 and t[1] <= RIGHT - 1 and not any(o is not t and o[2] > t[2] and abs(o[1] - t[1]) < SPREAD + SIZE[o[0]] for o in all)]
    return max(free, key=lambda t: FIT / max(FIT, SIZE[t[0]]) + t[2] / 100) if free else None

def hold(ms, where=None):
    """A finger held on the machine for so long. Gives what the log said from then until everything had come to rest again."""
    x, y = where or glass(); t0 = time.time(); sh(f"input swipe {x} {y} {x} {y} {int(ms)}")
    check(log.wait("home", 45, t0) is not None, f"after a hold of {int(ms)} ms the claw comes home"); end = time.time() + 20
    while time.time() < end:
        said = log.since(t0); names = [w[0] for w in said]; quiet = time.time() - log.all[-1][0]
        # A toy that was in the claw ends up somewhere: down the chute, or back in the pit (which then says where everything lies).
        if "grab" in names:
            after = names[names.index("slip") + 1:] if "slip" in names else names[names.index("home") + 1:]
            if "won" not in names and not ("slip" in names and "toys" in after): log.take(.3); continue
        # For a toy won another drops in, and comes to rest.
        if "won" in names and "toys" not in names[len(names) - names[::-1].index("won"):]: log.take(.3); continue
        if quiet >= 1.5: break
        log.take(.3)
    return log.since(t0)
def told(said, coins, ms, what):
    """What a try must be, however it comes out. Gives the coins after it, the kinds of the toys won in it, and how far the claw had gone when it was let go (None if it only went back)."""
    names = [w[0] for w in said if w[0] != "toys"]; won = [int(w[1]) for w in said if w[0] == "won"]; home = next(w for w in said if w[0] == "home")
    check(names[:1] == ["move"], f"{what}: the claw sets off: {names}")
    if "back" in names:
        check(names == ["move", "back", "home"] and int(home[1]) == coins, f"{what}: called back, it comes home and no coin is spent: {said}"); return coins, [], None
    drop = next((w for w in said if w[0] == "drop"), None); check(drop is not None and int(drop[2]) == coins - 1 and names[1] == "drop" and names[2] == "touch", f"{what}: let go, a coin is spent and the claw comes down on something: {names}")
    x = float(drop[1]); check(HOME + NEAR <= x <= min(RIGHT, HOME + SIDE * ms / 1000 + 5) + .01, f"{what}: it was let go where it had come to, {x} after {int(ms)} ms")
    check((names[3] == "grab") != (names[3] == "miss") and names.count("grab") + names.count("miss") == 1, f"{what}: it closes on a toy or on nothing: {names}")
    grab = next((w for w in said if w[0] == "grab"), None)
    if grab and grab[2] == "firm": check("slip" not in names and int(grab[1]) in won, f"{what}: a good hold lasts all the way, and the toy falls down the chute: {names}")
    if grab and grab[2] == "loose": check(names.count("slip") == 1 and names.index("slip") < names.index("home"), f"{what}: a poor hold slips on the way: {names}")
    if not grab: check("slip" not in names, f"{what}: nothing slips out of an empty claw")
    check(names.count("new") == len(won), f"{what}: for each toy won another drops in: {names}")
    # (The claw is home before a toy it let go has fallen down the chute: the coin for it comes after.)
    after = [w for w in said[said.index(home):] if w[0] == "won"]; check(int(home[1]) == coins - 1 + len(won) - len(after), f"{what}: the coins add up: {said}")
    return coins - 1 + len(won), won, x

if PART in ("", "play"):
    adb("install", "-r", DEBUG); log = Log(); WIDE, HIGH = (int(v) for v in re.search(r"(\d+)x(\d+)", sh("wm size")).groups())
    g = start(fresh=True); shot("1-start"); log.take(1)
    check(g["coins"] == COINS and g["won"] == 0 and g["panel"] is None and g["hint"] == "first", "the machine waits with its coins, and the first time it is said how to play")
    check(saved() is None and len(toys()) == 9, f"nothing is written down yet, and nine toys lie in the pit: {toys()}")
    def panel(is_): return lambda: (lambda s: s is not None and s["panel"] == is_)(machine())
    def hold_up(): tap(find("잠깐 멈춤")); check(panel("held"), "the game is stopped")
    hold_up(); tap(find("놀이 방법")); check(panel("rules"), "the rules open"); shot("2-rules"); sh("input keyevent 4"); check(panel("held"), "back closes them"); sh("input keyevent 4"); check(lambda: (lambda s: s is not None and s["panel"] is None and s["hint"] == "first")(machine()), "and back once more goes on")
    def set_sound(): return re.search(r'name="sound" value="(\w+)"', save())
    hold_up(); tap(find("소리")); check(lambda: (set_sound() or [0, 0])[1] == "false", "the sound can be turned off"); g = start(); check((set_sound() or [0, 0])[1] == "false", "and stays off"); hold_up(); tap(find("소리")); check(lambda: (set_sound() or [0, 0])[1] == "true", "and on again"); tap(find("계속하기")); check(panel(None), "계속하기 goes on")
    def shelf(name):
        """By way of the title to the shelf, and back to the run, which is as it was. Gives what the shelf says."""
        was = machine(); hold_up(); tap(find("처음 화면으로")); check(lambda: named("모은 인형"), "the title"); time.sleep(.8); tap(find("모은 인형")); check(lambda: any(re.fullmatch(r"\d+가지 가운데 \d+가지", w) for w in says()), "the shelf opens"); w = says(); shot(name)
        sh("input keyevent 4"); time.sleep(.8); on = "이어 하기" if was["hint"] is None else "게임 시작"; check(lambda: named(on), f"back closes it, and there is {on}"); tap(find(on)); check(lambda: (lambda s: s is not None and (s["coins"], s["won"], s["panel"]) == (was["coins"], was["won"], None))(machine()), "the machine is as it was left"); return w
    w = shelf("5-shelf-empty"); check("12가지 가운데 0가지" in w and w.count("아직 못 뽑은 인형") == 12, f"the shelf is empty: {w}")
    log.take(1); coins = COINS; mine = [0] * 12

    # A short touch: the claw sets off and comes back, and no coin is spent.
    coins, _, x = told(hold(250), coins, 250, "a short touch"); check(x is None, "a short touch is no try")
    check(lambda: (lambda s: s is not None and s["coins"] == COINS and s["hint"] is None)(machine()), "the coins are all there, and how to play is no longer said")

    # Tries. The first two are let go after a set time, and tell how fast the claw goes here; those after them are aimed at the toy a careful player would go for.
    pace = []; firm = 0; tries = 0
    while coins > 2 and sum(mine) < 2 and tries < 9:
        tries += 1; t = pick(); far = (t[1] if t else 55) - HOME; ms = 1000 * far / (sum(pace) / len(pace)) if len(pace) >= 2 else (1500, 2600)[len(pace)]
        said = hold(ms); coins, won, x = told(said, coins, ms, f"try {tries}")
        if x is not None and x < RIGHT - .5: pace.append((x - HOME) / (ms / 1000)); pace = pace[-3:]
        for k in won: mine[k] += 1
        firm += any(w[0] == "grab" and w[2] == "firm" for w in said)
        if tries == 2: shot("3-tries")
        print(f"try {tries}: aimed at {t}, let go at {x} after {int(ms)} ms (the claw goes {pace[-1] if pace else 0:.1f} a second); {[' '.join(w) for w in said if w[0] != 'toys']}", flush=True)
    check(sum(mine) >= 1, f"aimed, a toy is won within {tries} tries ({firm} good holds)")
    g = machine(); shot("4-won"); check(g["coins"] == coins and g["won"] == sum(mine), f"the screen counts the same: {g['coins']} coins, {g['won']} toys for {coins}, {sum(mine)}")
    check(lambda: saved() == f"1;0;0;{','.join(map(str, mine))}", f"the toys are on the shelf at once, before the run has ended: {saved()}")
    w = shelf("5-shelf")
    check(f"12가지 가운데 {sum(1 for n in mine if n)}가지" in w and all((f"{NAMES[k]} {mine[k]}개" in w) == (mine[k] > 0) for k in range(12)) and w.count("아직 못 뽑은 인형") == sum(1 for n in mine if not n), f"with what was won: {w}")
    hold_up(); t = time.time(); x, y = glass(); sh(f"input swipe {x} {int(HIGH * .93)} {x} {int(HIGH * .93)} 700"); check(panel(None), "a touch beside the panel closes it"); check([w[0] for w in log.since(t) if w[0] != "toys"] == ["resumed"], "and is no hold on the machine")

    # Put aside while the finger is down: the claw is called home, and no coin is spent.
    t = time.time(); x, y = glass(); held = subprocess.Popen(["adb", "shell", f"input swipe {x} {y} {x} {y} 7000"], stdout=subprocess.DEVNULL, stderr=subprocess.DEVNULL)
    check(log.wait("move", 12, t) is not None, "a long hold sets the claw off"); time.sleep(.8); sh("input keyevent 3"); check(log.wait("back", 6, t) is not None, "leaving the app while the claw is on its way calls it back"); held.wait(timeout=30)
    sh(f"am start -W -n {PKG}/com.jeiel85.ppopgi.ui.MainActivity"); h = log.wait("home", 20, t); check(h is not None and int(h[1]) == coins and not log.said("drop", t), f"and it comes home without a try: {h}")
    check(lambda: (lambda s: s is not None and s["coins"] == coins and s["panel"] is None)(machine()), "the coins are as they were")

    # The rest of the coins, spent astride the chute's wall (where nothing is to be had), until the run is over.
    ms = 1000 * 10 / (sum(pace) / len(pace)); spent = 0
    while not log.said("over") and spent < 40:
        spent += 1; before = sum(mine); coins, won, x = told(hold(ms), coins, ms, f"coin {spent}")
        for k in won: mine[k] += 1
        if coins == 0: check(log.wait("over", 15, 0) is not None, "the coins spent, the run is over")
    over = log.said("over"); check(len(over) == 1 and int(over[0][1]) == sum(mine) and coins == 0, f"the run is over with what was won: {over}, {sum(mine)} toys, {coins} coins")
    check(lambda: (machine() or {}).get("panel") == "over", "the end is said"); g = machine(); shot("6-over")
    check(named(f"인형 {sum(mine)}개", g["xml"]) and named(f"한 판 최고 {sum(mine)}개", g["xml"]) and not named("새 기록", g["xml"]) and [w for w in says(g["xml"]) if w in NAMES] == [NAMES[k] for k in range(12) for _ in range(mine[k])], f"the panel shows the toys of the run; a first run beats nothing: {says(g['xml'])}")
    check(lambda: saved() == f"1;{sum(mine)};1;{','.join(map(str, mine))}", f"written down: {saved()}")
    t = time.time(); x, y = glass(); sh(f"input swipe {x} {int(HIGH * .93)} {x} {int(HIGH * .93)} 700"); time.sleep(.5); check(not [w for w in log.since(t) if w[0] != "toys"], "a touch beside the end panel does nothing")
    t = time.time(); tap(find("다시 하기", g["xml"])); check(log.wait("again", 4, t) == ["again"], "again"); check(log.wait("toys", 4, t) is not None and len(toys()) == 9, "a new pit of nine")
    check(lambda: (lambda s: s is not None and s["coins"] == COINS and s["won"] == 0 and s["panel"] is None and s["hint"] == "later")(machine()), "a new run waits, and how to play is said in short")
    kept = saved()

    # Other shapes of screen: opened anew in each, a try is made and counted.
    def whole(what, wide, high):
        global WIDE, HIGH
        WIDE, HIGH = wide, high; g = start(); shot(what.replace(" ", "-")); log.take(1); check(g["panel"] is None and g["coins"] == COINS and g["hint"] == "later", f"{what}: the machine waits")
        ms = 1000 * 30 / (sum(pace) / len(pace)); c, won, x = told(hold(ms), COINS, ms, what); check(x is not None, f"{what}: a try is made")
        check(lambda: (lambda s: s is not None and s["coins"] == c and s["won"] == len(won))(machine()), f"{what}: and counted")
    W0, H0 = WIDE, HIGH
    sh("wm size 720x1280; wm density 320"); time.sleep(2); whole("a small phone", 720, 1280)
    sh("wm size reset; wm density reset; settings put system accelerometer_rotation 0; settings put system user_rotation 1"); time.sleep(3); whole("on its side", H0, W0)
    sh("settings put system user_rotation 0"); time.sleep(3); sh("settings put system font_scale 1.3"); time.sleep(2); whole("large letters", W0, H0)
    sh("settings put system font_scale 1.0"); time.sleep(1); WIDE, HIGH = W0, H0
    # (Only this app's crashes: another app of the emulator may well have crashed meanwhile.)
    crashes = adb("logcat", "-b", "crash", "-d"); bad = [l for l in crashes.splitlines() if "com.jeiel85.ppopgi" in l]
    check(not bad, f"nothing crashed: {bad[:3]}")

if PART in ("", "shell"):
    ms = 1300
    def drop():
        """A finger held for a little and lifted: the claw goes down close to the chute. Gives what the claw came home with ("home 9"). Held too short for this emulator, it is held longer the next time."""
        global ms
        for k in range(8):
            mark = shell.log.note(); x, y = shell.W // 2, shell.HIGH // 2; sh(f"input swipe {x} {y} {x} {y} {ms}")
            if shell.log.heard("drop|back", 10, mark) != "back": return mark
            shell.log.heard("home", 20, mark); ms = int(ms * 1.4)
        check(False, "a hold makes the claw go down")
    def begin(): drop()
    def finish():
        for n in range(40):
            mark = drop(); home = shell.log.heard("home", 45, mark); check(home is not None, f"try {n + 1}: the claw comes home")
            if shell.log.heard("over", 15 if home == "home 0" else .1, mark): return
        check(False, "the coins are spent at last")
    def released():
        global PKG
        PKG = "com.jeiel85.ppopgi"; x, y = shell.W // 2, shell.HIGH // 2; sh(f"input swipe {x} {y} {x} {y} {ms * 2}")
        check(lambda: (lambda s: s is not None and s["coins"] == COINS - 1 + s["won"] and s["hint"] is None)(machine()), "a try in the release build spends a coin", 30)
    shell.run(shell.Game(tag="ppopgi", name="인형 뽑기", out=OUT, debug=DEBUG, release=RELEASE, how=["한가운데 위", "동전"], rules=RULES, begin=begin, finish=finish, more=("모은 인형",), counts=False,
                         playing=lambda xml: machine(xml) is not None, released=released))
print("all good", flush=True)
