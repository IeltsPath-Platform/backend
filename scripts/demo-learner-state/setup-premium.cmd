@echo off
rem First time on a machine: fills premium@ielts.demo with the adaptive demo state and keeps its Premium.
rem Deletes the account's study data first (a CSV copy goes to %USERPROFILE%\ieltspath-demo-backups).
set PGPORT=5440
set DEMO_LEARNER_PASSWORD=12345678
python "%~dp0seed_demo_learner.py" setup --email premium@ielts.demo --keep-premium --yes
pause
