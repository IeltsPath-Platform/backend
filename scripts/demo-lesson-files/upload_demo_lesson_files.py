#!/usr/bin/env python3
"""Builds the demo lesson PDFs of IELTS 6.0 and uploads them to the private media bucket.

Needed only for a storage project that does not have the files yet: the Content migration V156 points lesson resources
at lesson-document/demo-seed-261201/<lesson>-{slide,handout,practice}.pdf.

    SUPABASE_URL=... SUPABASE_SECRET_KEY=... python upload_demo_lesson_files.py

Optional: CONTENT_MEDIA_PREMIUM_BUCKET (default media-premium), CHROME_PATH (a Chrome or Edge executable used to print
the PDFs). A file that is already in the bucket is left as it is.
"""
import html
import json
import os
import pathlib
import shutil
import subprocess
import sys
import tempfile
import urllib.error
import urllib.request

HERE = pathlib.Path(__file__).resolve().parent
PREFIX = "lesson-document/demo-seed-261201"
KINDS = ("slide", "handout", "practice")
CSS = ("body{font-family:'Segoe UI',Arial,sans-serif;color:#14213d;margin:0}h1,h2{color:#0b2a5b}"
       ".k{color:#1e5bd8;font-weight:700}li{margin:.5em 0;line-height:1.45}"
       ".w{display:inline-block;background:#e8f0fe;border-radius:8px;padding:6px 14px;margin:6px}"
       ".ex{background:#fff4e5;border-left:6px solid #d79b00;padding:14px 18px}.line{border-bottom:1px solid #999;height:2.2em}")
SLIDE_CSS = ("@page{size:1280px 720px;margin:0}section{height:720px;box-sizing:border-box;padding:64px 90px;"
             "page-break-after:always;font-size:30px;overflow:hidden}h1{font-size:54px}h2{font-size:42px}")
PAGE_CSS = "@page{size:A4;margin:18mm}body{font-size:12.5pt}"


def browser():
    candidates = [os.environ.get("CHROME_PATH"),
                  r"C:\Program Files (x86)\Microsoft\Edge\Application\msedge.exe",
                  r"C:\Program Files\Google\Chrome\Application\chrome.exe",
                  "/Applications/Google Chrome.app/Contents/MacOS/Google Chrome",
                  shutil.which("google-chrome"), shutil.which("chromium"), shutil.which("chromium-browser")]
    for candidate in candidates:
        if candidate and os.path.isfile(candidate):
            return candidate
    sys.exit("No Chrome or Edge found; set CHROME_PATH.")


def page(lesson, kind):
    e = html.escape
    head = f"<div class=k>IELTS 6.0 · {lesson['skill'].title()}</div>"
    points = "".join(f"<li>{e(p)}</li>" for p in lesson["points"])
    words = "".join(f"<span class=w>{e(w)}</span>" for w in lesson["words"])
    if kind == "slide":
        slides = [f"{head}<h1 style='margin-top:150px'>{e(lesson['title'])}</h1><p>Slide bài giảng</p>",
                  f"{head}<h2>Điểm cần nhớ</h2><ul>{points}</ul>",
                  f"{head}<h2>Ví dụ</h2><p class=ex>{e(lesson['example'])}</p><p>{e(lesson['why'])}</p>",
                  f"{head}<h2>Lỗi thường gặp</h2><p class=ex>{e(lesson['mistake'])}</p><h2>Từ vựng</h2><div>{words}</div>",
                  f"{head}<h2>Thử ngay</h2><ol>{''.join(f'<li>{e(t)}</li>' for t, _ in lesson['tasks'])}</ol>"]
        body, css = "".join(f"<section>{s}</section>" for s in slides), CSS + SLIDE_CSS
    elif kind == "handout":
        body = (f"{head}<h1>{e(lesson['title'])}</h1><h2>Điểm cần nhớ</h2><ul>{points}</ul><h2>Ví dụ</h2>"
                f"<p class=ex>{e(lesson['example'])}</p><p>{e(lesson['why'])}</p><h2>Lỗi thường gặp</h2>"
                f"<p>{e(lesson['mistake'])}</p><h2>Từ vựng trong bài</h2><div>{words}</div>")
        css = CSS + PAGE_CSS
    else:
        tasks = "".join(f"<li>{e(t)}<div class=line></div></li>" for t, _ in lesson["tasks"])
        answers = "".join(f"<li>{e(a)}</li>" for _, a in lesson["tasks"])
        body = (f"{head}<h1>Bài tập luyện thêm: {e(lesson['title'])}</h1><ol>{tasks}</ol>"
                f"<h2 style='margin-top:48px'>Đáp án gợi ý</h2><ol>{answers}</ol>")
        css = CSS + PAGE_CSS
    return f"<!doctype html><meta charset=utf-8><style>{css}</style>{body}"


def upload(base, key, bucket, name, content):
    request = urllib.request.Request(
        f"{base}/storage/v1/object/{bucket}/{PREFIX}/{name}", data=content, method="POST",
        headers={"Authorization": f"Bearer {key}", "apikey": key, "Content-Type": "application/pdf"})
    try:
        with urllib.request.urlopen(request, timeout=60):
            return "uploaded"
    except urllib.error.HTTPError as error:
        detail = error.read().decode(errors="replace")[:200]
        if "Duplicate" in detail:
            return "already there"
        sys.exit(f"Upload of {name} failed: {error.code} {detail}")


def main():
    base, key = os.environ.get("SUPABASE_URL", "").rstrip("/"), os.environ.get("SUPABASE_SECRET_KEY", "")
    if not base or not key:
        sys.exit("Set SUPABASE_URL and SUPABASE_SECRET_KEY.")
    bucket = os.environ.get("CONTENT_MEDIA_PREMIUM_BUCKET") or "media-premium"
    lessons = json.loads((HERE / "lessons.json").read_text(encoding="utf-8"))
    executable = browser()
    counts = {"uploaded": 0, "already there": 0}
    with tempfile.TemporaryDirectory(ignore_cleanup_errors=True) as folder:
        work = pathlib.Path(folder)
        for lesson in lessons:
            for kind in KINDS:
                name = f"{lesson['code'].lower()}-{kind}"
                source, target = work / f"{name}.html", work / f"{name}.pdf"
                source.write_text(page(lesson, kind), encoding="utf-8")
                subprocess.run([executable, "--headless=new", "--disable-gpu", f"--user-data-dir={work / 'profile'}",
                                "--no-pdf-header-footer", f"--print-to-pdf={target}", source.as_uri()],
                               capture_output=True, timeout=60, check=False)
                if not target.is_file():
                    sys.exit(f"Could not print {name}.pdf")
                counts[upload(base, key, bucket, target.name, target.read_bytes())] += 1
    print(f"{counts['uploaded']} uploaded, {counts['already there']} already there")


if __name__ == "__main__":
    main()
