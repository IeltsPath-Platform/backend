@echo off
rem Puts premium@ielts.demo back to the saved demo state. No service restart needed.
set PGPORT=5440
python "%~dp0seed_demo_learner.py" restore --email premium@ielts.demo
pause
