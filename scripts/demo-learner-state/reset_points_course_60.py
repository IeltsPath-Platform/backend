"""Puts points@ielts.demo back to "nothing studied yet" in the IELTS 6.0 course (local database only).

Deletes the account's lessons, answers, essays, reviews, mastery, study time and XP in learning_db.
Keeps the account, its points and Premium (access_db), the course unlock, goals, settings and placement.
Streak, XP, badges and mastery are not stored per course, so the script stops if the account has
studied another course. A CSV copy of the deleted rows goes to ~/ieltspath-demo-backups.

    python reset_points_course_60.py          ask, then delete
    python reset_points_course_60.py --check  only count what would be deleted
"""

import datetime
import pathlib
import sys

sys.dont_write_bytecode = True

from seed_demo_learner import DB_HOST, LOCAL, RESET_TABLES, psql, quote, sql, user_of

EMAIL = "points@ielts.demo"
COURSE_CODE = "IELTS_6_0"

KEPT = {"learner_course_unlocks", "learner_settings", "learning_goals", "study_goal_history",
        "learner_placements", "placement_assignments", "placement_speaking_jobs", "reward_grants"}
EXTRA = ["ai_result_reports", "writing_counted_prompts", "work_items"]
# Rows removed by a cascade, copied through their parent so the backup is complete.
CASCADED = {"speaking_recordings": "speaking_submissions", "speaking_analyses": "speaking_submissions",
            "speaking_grading_contexts": "speaking_submissions", "speaking_examiner_outcomes": "speaking_submissions",
            "speaking_human_review_requests": "speaking_submissions", "study_activity_intervals": "study_sessions",
            "study_heartbeat_receipts": "study_sessions"}
CASCADE_KEY = {"study_activity_intervals": "session_id", "study_heartbeat_receipts": "session_id"}


def filters(user_id, course_id):
    """Table name to the condition of the rows to delete, in delete order."""
    user = quote(user_id)
    existing = set(sql("learning_db", "select table_name from information_schema.tables where table_schema='public';"))
    result = {}
    for table in [t for t in RESET_TABLES if t not in KEPT] + EXTRA:
        if table not in existing or table in CASCADED:
            continue
        if table == "diagnostic_probes":
            result[table] = f"session_id in (select id from diagnostic_sessions where user_id={user})"
        elif table == "work_items":
            result[table] = f"subject_user_id={user}"
        elif table == "topic_progress":
            result[table] = f"user_id={user} and course_id={quote(course_id)}"
        else:
            result[table] = f"user_id={user}"
    return result, existing


def other_course_study(user_id, course_id):
    topics = ",".join(quote(t) for t in sql("content_db", f"select id from topics where course_id={quote(course_id)};"))
    user = quote(user_id)
    return int(sql("learning_db", f"""select
        (select count(*) from lesson_progress where user_id={user} and topic_id not in ({topics}))
      + (select count(*) from study_sessions where user_id={user} and course_id is not null
           and course_id<>{quote(course_id)});""")[0])


def main():
    if hasattr(sys.stdout, "reconfigure"):
        sys.stdout.reconfigure(encoding="utf-8")
    if DB_HOST not in LOCAL:
        sys.exit("This script only runs against a database on this machine.")
    user_id = user_of(EMAIL)
    course_id = sql("content_db", f"select id from courses where code={quote(COURSE_CODE)};")[0]
    if other_course_study(user_id, course_id):
        sys.exit(f"{EMAIL} has also studied another course. Nothing was deleted.")
    where, existing = filters(user_id, course_id)

    counts = {t: int(sql("learning_db", f"select count(*) from {t} where {c};")[0]) for t, c in where.items()}
    print(f"{EMAIL} - rows to delete:")
    for table, count in counts.items():
        if count:
            print(f"  {table}: {count}")
    if not any(counts.values()):
        print("  nothing, the account is already clean.")
        return
    if "--check" in sys.argv:
        return
    if input("Type yes to delete: ").strip().lower() != "yes":
        sys.exit("Nothing was deleted.")

    folder = pathlib.Path.home() / "ieltspath-demo-backups" / f"points-course60-{datetime.datetime.now():%y%m%d-%H%M%S}"
    folder.mkdir(parents=True)
    selects = {t: f"select * from {t} where {c}" for t, c in where.items()}
    for child, parent in CASCADED.items():
        if child in existing:
            key = CASCADE_KEY.get(child, "submission_id")
            selects[child] = f"select * from {child} where {key} in (select id from {parent} where {where[parent]})"
    for table, select in selects.items():
        content = psql("learning_db", f"copy ({select}) to stdout with csv header;")
        if content.count(b"\n") > 1:
            (folder / f"{table}.csv").write_bytes(content)

    sql("learning_db", "begin;\n" + "".join(f"delete from {t} where {c};\n" for t, c in where.items()) + "commit;")
    print(f"Done. Copy of the deleted rows: {folder}")
    print("Reload the page (F5).")


if __name__ == "__main__":
    main()
