@echo off
rem First time on a machine: fills h2@gmail.com with the demo state. Asks for its password.
python "%~dp0seed_demo_learner.py" setup --email h2@gmail.com
pause
