#!/usr/bin/env python3
"""Puts one learner account on this machine into the state used to demo adaptive learning (course IELTS 6.0).

The script acts as the learner through the Gateway, so Learning's own rules create the scores and reviews. Only three
things are written straight into the local database: evidence is moved a few days back (a tier needs answers from two
days), the IELTS 6.0 Reading skill is unlocked, and mastery profiles are cleared so Learning rebuilds them.

Needs: the services running locally, content-service migrated up to V183, a learner account with no study data,
psql, and backend/.env.

With the compose database, set PGPORT=5440 first.

On a new machine, one command does everything (h2@gmail.com, registered first through
POST /api/users/register). It resets the account, fills it, waits while you restart LearningServiceApplication,
finishes and saves the snapshot that restore (or reset-premium.cmd) puts back:

    python seed_demo_learner.py setup --email h2@gmail.com

It also cancels the account's Premium subscription, unless --keep-premium is given (premium@ielts.demo):
use it on demo accounts only.

The steps one by one:

    set DEMO_LEARNER_PASSWORD=...        (or leave it unset to be asked)
    python seed_demo_learner.py seed   --email you@example.com
    -- restart LearningServiceApplication and wait until it is up --
    python seed_demo_learner.py finish --email you@example.com
    python seed_demo_learner.py keys                          answer keys of the sets the demo can show

To demo again and again, save the prepared state once and put it back before each run (seconds, no restart):

    python seed_demo_learner.py snapshot --email you@example.com
    python seed_demo_learner.py restore  --email you@example.com

"seed --reset" first deletes this account's study data in learning_db (a CSV copy is kept in
~/ieltspath-demo-backups). Use it only on a demo
account: course unlocks and XP of the account go too. DEMO_LEARNER_TOKEN may replace email and password.

The result:
  - Reading: DEMO_READING L1-L3 done, L3 Practice left to do live; DR_IDEA_OR_DETAIL weak with the error
    DETAIL_AS_MAIN_IDEA and an optional error review; DR_TOPIC_SENTENCE due for review.
  - Reading, prerequisite check: an optional review of R60_SUMMARY_COMPLETION with its first set open.
  - Listening: DEMO_LISTENING done, topic test open, LS_NUM worth consolidating.
"""
import argparse
import base64
import datetime
import getpass
import glob
import json
import os
import pathlib
import shutil
import subprocess
import sys
import time
import urllib.error
import urllib.parse
import urllib.request
import uuid

BACKEND = pathlib.Path(__file__).resolve().parents[2]
GATEWAY = os.environ.get("DEMO_GATEWAY_URL", "http://localhost:8080").rstrip("/")
DB_HOST, DB_PORT = os.environ.get("PGHOST", "localhost"), os.environ.get("PGPORT", "5432")
LOCAL = ("localhost", "127.0.0.1", "::1")

# Learner rows of learning_db, children before parents. Used by --reset only.
RESET_TABLES = """diagnostic_probes diagnostic_sessions review_sets review_theory_checks review_items practice_attempts
human_review_outcomes human_review_requests lesson_writing_submissions assessment_result_versions course_outcomes
course_progress course_study_activity course_test_assignments daily_quests essay_grading_jobs kp_evidence
kp_mastery_profiles league_members learner_badges learner_course_unlocks learner_flags learner_hearts learner_league
learner_monthly_snapshots learner_placements learner_settings learner_streaks learner_weekly_snapshots learner_xp
learning_activities learning_goals lesson_exercise_submissions lesson_practice_passes lesson_progress llm_daily_usage
placement_assignments placement_speaking_jobs practice_sessions practice_test_assignments question_attempt_events
remediation_flags reward_grants speaking_submissions study_activity_intervals study_daily_totals study_goal_history
study_sessions topic_progress topic_test_assignments writing_counted_prompts xp_ledger""".split()


def read_env():
    path = BACKEND / ".env"
    if not path.is_file():
        sys.exit(f"{path} is missing.")
    lines = path.read_text(encoding="utf-8").splitlines()
    return {k.strip(): v.strip().strip('"') for k, v in (l.split("=", 1) for l in lines if "=" in l and not l.startswith("#"))}


def find_psql():
    found = os.environ.get("PSQL") or shutil.which("psql")
    if not found:
        installed = sorted(glob.glob(r"C:\Program Files\PostgreSQL\*\bin\psql.exe"))
        found = installed[-1] if installed else None
    return found or sys.exit("psql not found; set PSQL to its path.")


ENV = read_env()


def psql(database, query):
    """Runs the statements and returns psql's raw output."""
    password = ENV.get(database.upper().replace("_DB", "") + "_DB_PASSWORD") or ENV.get("POSTGRES_PASSWORD", "")
    env = dict(os.environ, PGPASSWORD=password, PGCLIENTENCODING="UTF8")
    env.pop("PGHOSTADDR", None)
    env.pop("PGSERVICE", None)
    run = subprocess.run([find_psql(), "-h", DB_HOST, "-p", DB_PORT, "-U", os.environ.get("PGUSER", "postgres"),
                          "-d", database, "-v", "ON_ERROR_STOP=1", "-q", "-At", "-f", "-"],
                         input=query if isinstance(query, bytes) else query.encode("utf-8"), capture_output=True, env=env)
    if run.returncode != 0:
        sys.exit(f"{database}: {run.stderr.decode('utf-8', 'replace').strip()}")
    return run.stdout


def sql(database, query):
    """Runs the statements and returns the output rows, columns separated by '|'."""
    return [line for line in psql(database, query).decode("utf-8").splitlines() if line]


def quote(value):
    return "'" + str(value).replace("'", "''") + "'"


def one(database, query, what):
    rows = sql(database, query)
    return rows[0] if rows else sys.exit(f"{what} is not in {database}. Is content-service migrated to V183?")


def lesson_id(topic, code):
    return one("content_db", "select l.id from lessons l join topics t on t.id=l.topic_id "
               f"where t.code={quote(topic)} and l.code={quote(code)};", f"Lesson {topic}/{code}")


def point_id(code):
    return one("content_db", f"select id from knowledge_points where code={quote(code)};", f"Knowledge point {code}")


class Learner:
    def __init__(self, token):
        self.token = token
        payload = token.split(".")[1]
        self.id = str(uuid.UUID(json.loads(base64.urlsafe_b64decode(payload + "=" * (-len(payload) % 4)))["sub"]))

    def call(self, method, path, body=None, expect=(200, 201)):
        request = urllib.request.Request(
            GATEWAY + path, data=None if body is None else json.dumps(body).encode(), method=method,
            headers={"Authorization": f"Bearer {self.token}", "Content-Type": "application/json"})
        try:
            with urllib.request.urlopen(request, timeout=120) as response:
                raw = response.read()
                return json.loads(raw) if raw else None
        except urllib.error.HTTPError as error:
            detail = error.read().decode("utf-8", "replace")[:300]
            if error.code in expect:
                return None
            sys.exit(f"{method} {path} -> {error.code} {detail}")

    def refill_hearts(self):
        sql("learning_db", "update learner_hearts set hearts=max_hearts, last_regen_at=now(), updated_at=now() "
            f"where user_id={quote(self.id)};")

    # Answers are taken from the question's answer spec: "right", "wrong" or "trap" (a distractor with an error code).
    def answers(self, question_ids, modes):
        rows = sql("content_db", "select id, answer_spec::text, coalesce(options::text,'[]') from question_versions where id in ("
                   + ",".join(map(quote, question_ids)) + ");")
        known = {r.split("|", 2)[0]: r.split("|", 2)[1:] for r in rows}
        result = []
        for index, question in enumerate(question_ids):
            mode = modes if isinstance(modes, str) else (modes[index] if index < len(modes) else "right")
            spec, options = (json.loads(part) for part in known[question])
            correct = spec.get("correct") or (spec.get("accepted") or [None])[0]
            if mode == "right":
                value = correct
            elif spec.get("type") != "CHOICE":
                value = "zzz"
            else:
                traps = spec.get("distractors") or {}
                others = [o["optionKey"] for o in options if o["optionKey"] != correct]
                value = sorted(traps)[0] if mode == "trap" and traps else ([k for k in others if k not in traps] or others)[0]
            result.append({"questionVersionId": question, "answer": value, "durationMs": 25000})
        return result

    def submit(self, path, question_ids, modes):
        self.refill_hearts()
        return self.call("POST", path, {"requestId": str(uuid.uuid4()), "answers": self.answers(question_ids, modes)})

    def do_lesson(self, lesson, modes="right"):
        view = self.call("GET", f"/api/learning/lessons/{lesson}")
        for block in view.get("blocks", []):
            if (block.get("blockKind") or block.get("blockType")) == "EXERCISE" and block.get("questions"):
                self.submit(f"/api/learning/lessons/{lesson}/exercises/{block['blockId']}/submissions",
                            [q["questionVersionId"] for q in block["questions"]], modes)

    def do_practice(self, lesson, modes="right", index=0):
        items = self.call("GET", f"/api/learning/lessons/{lesson}/practice-sets")["items"]
        attempt = self.call("POST", f"/api/learning/lessons/{lesson}/practice-attempts", {"packageId": items[index]["packageId"]})
        return self.submit_attempt(attempt, modes)

    def submit_attempt(self, attempt, modes):
        found = []

        def walk(node):
            if isinstance(node, dict):
                if "questionVersionId" in node and any(k in node for k in ("stem", "options", "type")):
                    found.append(node["questionVersionId"])
                for value in node.values():
                    walk(value)
            elif isinstance(node, list):
                for value in node:
                    walk(value)

        walk(attempt)
        attempt_id = attempt.get("attemptId") or attempt.get("id")
        return self.submit(f"/api/learning/practice-attempts/{attempt_id}/submissions", list(dict.fromkeys(found)), modes)

    def mark(self):
        return int(sql("learning_db", f"select coalesce(max(ordinal),0) from kp_evidence where user_id={quote(self.id)};")[0]), \
            int(sql("learning_db", f"select coalesce(max(ordinal),0) from question_attempt_events where user_id={quote(self.id)};")[0])

    def move_back(self, mark, days):
        """Moves everything answered since mark back by whole days."""
        evidence, events = mark
        user = quote(self.id)
        sql("learning_db", f"""
            update kp_evidence set created_at = created_at - interval '{days} days' where user_id={user} and ordinal > {evidence};
            update question_attempt_events set occurred_at = occurred_at - interval '{days} days'
            where user_id={user} and ordinal > {events};""")

    def spread_over_two_days(self, code):
        """A tier needs two days among the three newest practice answers of a point: if they share one day, the third
        newest and everything older go one day further back."""
        user, point = quote(self.id), quote(point_id(code))
        sql("learning_db", f"""
            with ranked as (
              select id, (created_at at time zone 'UTC')::date as day,
                     row_number() over (order by ordinal desc) as n
              from kp_evidence where user_id={user} and kp_id={point}
                and source in ('lesson_exercise','practice_set','free_practice'))
            update kp_evidence set created_at = created_at - interval '1 day'
            where id in (select id from ranked where n >= 3)
              and (select count(distinct day) from ranked where n <= 3) = 1;""")

    def pending_reviews(self, point, trigger):
        return sql("learning_db", f"select id from review_items where user_id={quote(self.id)} and knowledge_point_id={quote(point)} "
                   f"and trigger_kind={quote(trigger)} and status='PENDING';")


def set_ids(prefix):
    return sql("content_db", f"select id from content_packages where code like {quote(prefix + '%')} and status='PUBLISHED' order by code;")


def other_errors(learner, weak):
    """Two more error codes of the weak point, so the learner has three and the weakest one steers the review sets.

    Free practice picks its own set, so every set of the point but the wanted one counts as seen while a round starts.
    Both rounds are answered on the same day and spread afterwards: one day is not enough data for a tier, so no
    review is raised here. Scores near 67% and 33% keep both codes above "detail taken as main idea"."""
    user = quote(learner.id)
    every_set = sql("content_db", f"""select distinct p.id from content_packages p
        join content_sections s on s.package_version_id = p.current_published_version_id
        join section_questions sq on sq.section_id = s.id
        join question_knowledge_points k on k.question_version_id = sq.question_version_id
        where p.package_type = 'PRACTICE_SET' and p.status = 'PUBLISHED' and k.knowledge_point_id = {quote(weak)};""")
    plans = (("MAIN_IDEA_TOO_BROAD", ["trap", "right", "right", "right"]),
             ("WRONG_DETAIL_SELECTED", ["trap", "right", "trap", "right"]))
    marks = []
    for round_number in range(2):
        marks.append(learner.mark())
        for code, modes in plans:
            # Sets 1 and 2 are answered. Two unseen sets always stay for review, so all from this one on stay visible.
            visible = set_ids(f"PS-TRAP-{code}-")[round_number:]
            hidden = [s for s in every_set if s not in visible]
            stand_ins = [str(uuid.uuid4()) for _ in hidden]
            rows = ",".join(f"({quote(i)}, {user}, {quote(s)}, (select gen_random_uuid()), now(), now(), gen_random_uuid(), 'FREE', {quote(weak)})"
                            for i, s in zip(stand_ins, hidden))
            sql("learning_db", "insert into practice_attempts (id, user_id, package_id, package_version_id, started_at, submitted_at, "
                f"request_id, origin, knowledge_point_id) values {rows};")
            try:
                attempt = learner.call("POST", f"/api/learning/knowledge-points/{weak}/free-practice")
            finally:
                sql("learning_db", f"delete from practice_attempts where user_id={user} and id in ({','.join(map(quote, stand_ins))});")
            learner.submit_attempt(attempt, modes)
    learner.move_back(marks[1], 2)
    learner.move_back(marks[0], 2)


def reading(learner):
    lessons = {code: lesson_id("DEMO_READING", code) for code in ("L1", "L2", "L3")}
    weak = point_id("DR_IDEA_OR_DETAIL")

    mark = learner.mark()
    learner.do_lesson(lessons["L1"])
    learner.move_back(mark, 3)
    mark = learner.mark()
    learner.do_practice(lessons["L1"])
    learner.move_back(mark, 2)

    mark = learner.mark()
    learner.do_lesson(lessons["L2"])
    learner.move_back(mark, 1)
    mark = learner.mark()
    learner.do_practice(lessons["L2"])
    learner.move_back(mark, 2)

    mark = learner.mark()
    learner.do_lesson(lessons["L3"])
    learner.move_back(mark, 1)

    other_errors(learner, weak)

    # Trap answers on two days make the error a priority, which raises the optional error review.
    def trap_round():
        attempt = learner.call("POST", f"/api/learning/knowledge-points/{weak}/free-practice")
        learner.submit_attempt(attempt, "trap")

    mark = learner.mark()
    trap_round()
    trap_round()
    learner.move_back(mark, 2)
    for _ in range(3):
        mark = learner.mark()
        trap_round()
        if learner.pending_reviews(weak, "ERROR_PATTERN"):
            break
    else:
        print("  warning: no ERROR_PATTERN review was raised")
    print("Reading: L1-L3 done, L3 Practice left to do")


def listening(learner):
    first, second = lesson_id("DEMO_LISTENING", "LS1"), lesson_id("DEMO_LISTENING", "LS2")
    mark = learner.mark()
    learner.do_lesson(first, ["wrong", "right", "right", "right"])
    learner.do_lesson(first)
    learner.do_practice(first, ["right", "wrong", "right"], 0)
    learner.do_practice(first, "right", 1)
    learner.move_back(mark, 2)
    mark = learner.mark()
    learner.do_lesson(second)
    learner.move_back(mark, 1)
    mark = learner.mark()
    learner.do_practice(second)
    learner.move_back(mark, 1)
    print("Listening: LS1-LS2 done, topic test open")


def summary_completion(learner):
    """The slide's chain starts at R60_SUMMARY_COMPLETION, behind earlier Reading topics and a paid skill."""
    course = one("content_db", "select id from courses where code='IELTS_6_0';", "Course IELTS_6_0")
    target = one("content_db", "select id from topics where code='IELTS_6_0_READING';", "Topic IELTS_6_0_READING")
    first, second = lesson_id("IELTS_6_0_READING", "R60-1"), lesson_id("IELTS_6_0_READING", "R60-2")
    point = point_id("R60_SUMMARY_COMPLETION")
    user = quote(learner.id)
    sql("learning_db", f"""insert into learner_course_unlocks (user_id, course_id, skill, point_cost, request_id, status, activated_at)
        select {user}, {quote(course)}, 'READING', 0, gen_random_uuid(), 'ACTIVE', now()
        where not exists (select 1 from learner_course_unlocks where user_id={user} and course_id={quote(course)}
                          and status<>'CANCELLED' and (skill='READING' or skill is null));""")
    learner.call("GET", "/api/learning/topics")
    # Earlier Reading topics count as passed only while the two lessons are done, then go back.
    earlier = sql("learning_db", f"""select topic_id from topic_progress p where user_id={user} and course_id={quote(course)}
        and passed_at is null and skill='READING' and sequence_order <
        (select sequence_order from topic_progress where user_id={user} and topic_id={quote(target)});""")
    ids = ",".join(map(quote, earlier))
    try:
        if earlier:
            sql("learning_db", f"update topic_progress set passed_at=now() where user_id={user} and topic_id in ({ids});")
        learner.do_lesson(first)
        learner.do_practice(first)
        learner.do_lesson(second)
        learner.do_practice(second, ["right", "wrong", "wrong"])
    finally:
        if earlier:
            sql("learning_db", f"update topic_progress set passed_at=null where user_id={user} and topic_id in ({ids});")

    reviews = learner.pending_reviews(point, "PRACTICE")
    if not reviews:
        sys.exit("No review of R60_SUMMARY_COMPLETION was raised.")
    review = learner.call("GET", f"/api/learning/reviews/{reviews[0]}")
    if review.get("stage") == "THEORY":
        questions = [q["questionVersionId"] for q in review.get("quickCheck") or []]
        learner.call("POST", f"/api/learning/reviews/{reviews[0]}/theory-check",
                     {"requestId": str(uuid.uuid4()), "answers": learner.answers(questions, "right") if questions else []})
        learner.call("GET", f"/api/learning/reviews/{reviews[0]}")
    print("Summary completion: optional review with set 1 open")


def learner_rows(user_id):
    """The learner's tables in delete order, the rows of each table to copy, and the filters of the special ones."""
    user = quote(user_id)
    existing = set(sql("learning_db", "select table_name from information_schema.tables where table_schema='public';"))
    condition = {"diagnostic_probes": f"session_id in (select id from diagnostic_sessions where user_id={user})"}
    tables = [t for t in RESET_TABLES if t in existing]
    # Tables that a delete cascades into are copied through their parent's rows.
    children = {"speaking_recordings": "speaking_submissions", "speaking_analyses": "speaking_submissions",
                "speaking_grading_contexts": "speaking_submissions", "study_heartbeat_receipts": "study_sessions"}
    selects = {t: f"select * from {t} where {condition.get(t, f'user_id={user}')}" for t in tables}
    for child, parent in children.items():
        if child in existing:
            column, parent_key = one("learning_db", f"""select a.attname || '|' || b.attname from pg_constraint c
                join pg_attribute a on a.attrelid = c.conrelid and a.attnum = c.conkey[1]
                join pg_attribute b on b.attrelid = c.confrelid and b.attnum = c.confkey[1]
                where c.contype = 'f' and c.conrelid = '{child}'::regclass and c.confrelid = '{parent}'::regclass;""",
                                      f"The parent key of {child}").split("|")
            selects[child] = f"select * from {child} where {column} in (select {parent_key} from {parent} where user_id={user})"
    return tables, selects, condition


def snapshot_folder(user_id):
    return pathlib.Path.home() / "ieltspath-demo-backups" / f"snapshot-{user_id}"


def without_study_time(tables):
    """Study-time tracking changes while a page is open and plays no part in the demo, so it is left alone."""
    return [t for t in tables if not t.startswith("study_")]


def snapshot(user_id):
    """Saves the learner's study rows as they are now, to be put back by restore."""
    tables, selects, _ = learner_rows(user_id)
    folder = snapshot_folder(user_id)
    folder.mkdir(parents=True, exist_ok=True)
    order = without_study_time(list(reversed(tables)) + [t for t in selects if t not in tables])
    saved, script = [], ["begin isolation level repeatable read;"]
    for table in order:
        columns = sql("learning_db", "select column_name from information_schema.columns where table_schema='public' "
                      f"and table_name={quote(table)} and is_generated='NEVER' order by ordinal_position;")
        names = ", ".join(f'"{c}"' for c in columns)
        query = selects[table].replace("select * from", f"select {names} from", 1)
        # One \copy per line, all inside one transaction, so the tables agree with each other.
        script.append(f"\\copy ({query}) to '{(folder / f'{table}.copy').as_posix()}'")
        saved.append([table, names])
    script.append("commit;")
    psql("learning_db", "\n".join(script) + "\n")
    for table, _ in saved:
        path = folder / f"{table}.copy"
        path.write_bytes(path.read_bytes().replace(b"\r\n", b"\n"))
    (folder / "tables.json").write_text(json.dumps(saved), encoding="utf-8")
    print(f"Snapshot of {len(saved)} tables saved in {folder}")


def restore(user_id):
    """Puts the snapshot back in one transaction. No service restart is needed."""
    folder = snapshot_folder(user_id)
    if not (folder / "tables.json").is_file():
        sys.exit("There is no snapshot for this account. Run snapshot first.")
    tables, _, condition = learner_rows(user_id)
    user = quote(user_id)
    script = [b"begin;\n"]
    script += [f"delete from {t} where {condition.get(t, f'user_id={user}')};\n".encode() for t in without_study_time(tables)]
    for table, names in json.loads((folder / "tables.json").read_text(encoding="utf-8")):
        script += [f"copy {table} ({names}) from stdin;\n".encode(), (folder / f"{table}.copy").read_bytes(), b"\\.\n"]
    script.append(b"commit;\n")
    psql("learning_db", b"".join(script))
    print("Restored to the snapshot. Reload the page (F5).")


def user_of(email):
    rows = sql("user_db", f"select id from users where lower(email)=lower({quote(email)});")
    return rows[0] if rows else sys.exit(f"No account {email} in user_db.")


def reset(learner, email, assume_yes=False):
    if not assume_yes and input(f"Delete all study data of {email or learner.id} in learning_db? Type the account id to confirm "
             f"({learner.id}): ").strip() != learner.id:
        sys.exit("Nothing was deleted.")
    folder = pathlib.Path.home() / "ieltspath-demo-backups" / f"{learner.id[:8]}-{datetime.datetime.now():%y%m%d-%H%M%S}"
    folder.mkdir(parents=True)
    user = quote(learner.id)
    tables, selects, condition = learner_rows(learner.id)
    for table, select in selects.items():
        content = psql("learning_db", f"copy ({select}) to stdout with csv header;")
        if content.count(b"\n") > 1:
            (folder / f"{table}.csv").write_bytes(content)
    sql("learning_db", "begin;\n" + "".join(f"delete from {t} where {condition.get(t, f'user_id={user}')};\n" for t in tables) + "commit;")
    print(f"Study data deleted; copy kept in {folder}")


def wait_for_scores(user_id):
    """Learning rebuilds the profiles when it starts; this waits until every point with answers has one again."""
    user = quote(user_id)
    for _ in range(360):
        missing, present = sql("learning_db", f"""select
            (select count(distinct kp_id) from kp_evidence e where e.user_id={user} and not exists
               (select 1 from kp_mastery_profiles p where p.user_id=e.user_id and p.knowledge_point_id=e.kp_id)),
            (select count(*) from kp_mastery_profiles where user_id={user});""")[0].split("|")
        if int(present) and not int(missing):
            time.sleep(10)
            return
        time.sleep(5)
    sys.exit("No scores after 30 minutes. Restart LearningServiceApplication, then run: finish and snapshot")


def drop_premium(user_id):
    """The demo shows a free learner (Writing costs points, paid content locked); an older database may hold h2 as Premium."""
    ended = sql("access_db", f"""update subscriptions set status='CANCELLED', cancelled_at=now(), updated_at=now()
        where user_id={quote(user_id)} and status='ACTIVE' returning id;""")
    if ended:
        print("Premium of this demo account cancelled, so it behaves as a free learner.")


def setup(email, assume_yes, keep_premium=False):
    learner = sign_in(email)
    check_ready(learner)
    if sql("learning_db", f"select 1 from kp_evidence where user_id={quote(learner.id)} limit 1;"):
        reset(learner, email, assume_yes)
    if not keep_premium:
        drop_premium(learner.id)
    seed(learner, email, False)
    print("\nRestart LearningServiceApplication now. This window continues by itself.")
    wait_for_scores(learner.id)
    finish(sign_in(email))
    snapshot(learner.id)
    print("\nReady. To demo again: run the reset .cmd of this account (or restore --email " + email + ").")


def check_ready(learner):
    """Fails before anything is changed: content migrated, Gateway and Learning up."""
    one("content_db", "select 1 from content_packages where code='DEMO-PS-R60_SUMMARY_COMPLETION-5';", "The demo review sets")
    one("content_db", "select 1 from content_packages where code='PS-TRAP-WRONG_DETAIL_SELECTED-4';", "The error-code sets")
    for topic, code in (("DEMO_READING", "L3"), ("DEMO_LISTENING", "LS2"), ("IELTS_6_0_READING", "R60-2")):
        lesson_id(topic, code)
    learner.call("GET", "/api/learning/topics")


def unseen_l3_sets(learner):
    items = learner.call("GET", f"/api/learning/lessons/{lesson_id('DEMO_READING', 'L3')}/practice-sets")["items"]
    used = set(sql("learning_db", f"select package_id from practice_attempts where user_id={quote(learner.id)} "
                   f"union select package_id from review_sets where user_id={quote(learner.id)};"))
    return [i["code"] for i in items if i["packageId"] not in used]


def seed(learner, email, reset_first):
    check_ready(learner)
    if reset_first:
        reset(learner, email)
    if sql("learning_db", f"select 1 from kp_evidence where user_id={quote(learner.id)} limit 1;"):
        sys.exit("This account already has study data. Use another account, or add --reset.")
    learner.call("GET", "/api/learning/topics")
    reading(learner)
    listening(learner)
    summary_completion(learner)
    for code in ("DR_TOPIC_SENTENCE", "DEMO_READING_MAIN_IDEA", "DR_IDEA_OR_DETAIL", "LS_NUM", "LS_SPELL"):
        learner.spread_over_two_days(code)
    sql("learning_db", f"delete from kp_mastery_profiles where user_id={quote(learner.id)};")
    print("L3 Practice sets still unseen, pick one of these live: " + (", ".join(unseen_l3_sets(learner)) or "none"))
    print("\nNow restart LearningServiceApplication; it rebuilds the scores on startup. Then run: finish")


def finish(learner):
    user = quote(learner.id)
    if not sql("learning_db", f"select 1 from kp_mastery_profiles where user_id={user} limit 1;"):
        sys.exit("No scores yet. Restart LearningServiceApplication, wait until it is up, then run finish again.")
    due = quote(point_id("DR_TOPIC_SENTENCE"))
    where = f"where user_id={user} and knowledge_point_id={due}"
    # Eight more days in the past and no streak: the 7-day interval is over, and the daily recompute keeps it that way.
    sql("learning_db", f"""begin;
        update kp_evidence set created_at = created_at - interval '8 days' where user_id={user} and kp_id={due}
          and (select max(created_at) from kp_evidence where user_id={user} and kp_id={due}) > now() - interval '7 days';
        update kp_mastery_profiles set success_streak = 0,
          last_evidence_at = (select max(created_at) from kp_evidence where user_id={user} and kp_id={due}),
          next_review_at = (select max(created_at) from kp_evidence where user_id={user} and kp_id={due}) + interval '7 days',
          updated_at = now() {where};
        commit;""")
    # The demo answers many questions wrong on purpose; Practice cannot start without a heart.
    learner.refill_hearts()
    basket = learner.call("GET", "/api/learning/review-basket")
    print("Review basket:")
    for section, items in basket.items():
        if isinstance(items, list):
            print(f"  {section}: " + (", ".join(f"{i.get('name') or i.get('code')} [{i.get('reason') or i.get('tier')}]"
                                              for i in items) or "-"))


def keys():
    chain = ("R60_SUMMARY_COMPLETION", "PR_SENTENCE_COMPLETION", "TR_R_SCANNING", "R55_READ_SHORT_TEXTS", "DR_IDEA_OR_DETAIL")
    for code in chain:
        print(code)
        rows = sql("content_db", f"""select p.code || '|' || string_agg(coalesce(qv.answer_spec->>'correct', qv.answer_spec->'accepted'->>0, '?'),
                ' / ' order by sq.sort_order)
            from content_packages p
            join content_sections s on s.package_version_id = p.current_published_version_id
            join section_questions sq on sq.section_id = s.id
            join question_versions qv on qv.id = sq.question_version_id
            where p.package_type = 'PRACTICE_SET' and p.status = 'PUBLISHED' and exists (
              select 1 from content_sections s2 join section_questions sq2 on sq2.section_id = s2.id
              join question_knowledge_points q on q.question_version_id = sq2.question_version_id
              join knowledge_points k on k.id = q.knowledge_point_id
              where s2.package_version_id = p.current_published_version_id and k.code = {quote(code)})
            group by p.code order by p.code;""")
        for row in rows:
            name, answers = row.split("|", 1)
            print(f"  {name}: {answers}")


PASSWORDS = {}


def sign_in(email):
    token = os.environ.get("DEMO_LEARNER_TOKEN")
    if token:
        return Learner(token.strip())
    if not email:
        sys.exit("Give --email (or set DEMO_LEARNER_TOKEN).")
    password = PASSWORDS.get(email) or os.environ.get("DEMO_LEARNER_PASSWORD") or getpass.getpass(f"Password of {email}: ")
    PASSWORDS[email] = password
    request = urllib.request.Request(GATEWAY + "/auth/login", method="POST", headers={"Content-Type": "application/json"},
                                     data=json.dumps({"email": email, "password": password}).encode())
    try:
        with urllib.request.urlopen(request, timeout=60) as response:
            return Learner(json.loads(response.read())["accessToken"])
    except urllib.error.HTTPError as error:
        sys.exit(f"Sign-in failed: {error.code} {error.read().decode('utf-8', 'replace')[:200]}")


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    parser = argparse.ArgumentParser(description=__doc__, formatter_class=argparse.RawDescriptionHelpFormatter)
    parser.add_argument("command", choices=("setup", "seed", "finish", "keys", "snapshot", "restore"))
    parser.add_argument("--email")
    parser.add_argument("--yes", action="store_true", help="do not ask before deleting study data")
    parser.add_argument("--keep-premium", action="store_true", help="setup: leave the account's Premium subscription active")
    parser.add_argument("--reset", action="store_true", help="delete the account's study data first (demo accounts only)")
    args = parser.parse_args()
    if urllib.parse.urlparse(GATEWAY).hostname not in LOCAL or DB_HOST not in LOCAL:
        sys.exit("This script only runs against a Gateway and a database on this machine.")
    if args.command == "keys":
        return keys()
    if args.command in ("snapshot", "restore"):
        # Both work on the local database only, so no sign-in is needed.
        if not args.email:
            sys.exit("Give --email.")
        return (snapshot if args.command == "snapshot" else restore)(user_of(args.email))
    if args.command == "setup":
        if not args.email:
            sys.exit("Give --email.")
        return setup(args.email, args.yes, args.keep_premium)
    learner = sign_in(args.email)
    if args.command == "seed":
        seed(learner, args.email, args.reset)
    else:
        finish(learner)


if __name__ == "__main__":
    main()
