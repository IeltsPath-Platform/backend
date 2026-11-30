@echo off
rem Puts h2@gmail.com back to the saved demo state. No service restart needed.
python "%~dp0seed_demo_learner.py" restore --email h2@gmail.com
pause
