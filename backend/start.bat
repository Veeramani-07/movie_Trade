@echo off
REM ============================================================
REM  Tamil Cinema Battle - Backend Startup
REM  Edit the 4 lines below with your actual credentials
REM ============================================================

SET TMDB_API_KEY=0e93156207b045dc35f4aec19b2abc7a
SET TMDB_ACCESS_TOKEN=eyJhbGciOiJIUzI1NiJ9.eyJhdWQiOiIwZTkzMTU2MjA3YjA0NWRjMzVmNGFlYzE5YjJhYmM3YSIsIm5iZiI6MTc5NjYxNjA1NC43ODgsInN1YiI6IjZiMTYyZjc2MTIyNzNkYWIyOGQwZWE5OCIsInNjb3BlcyI6WyJhcGlfcmVhZCJdLCJ2ZXJzaW9uIjoxfQ.ma_5eaDWZ3efL9cq6ahdUAZLjknfNkxysEWZKQbVvd4
SET DB_USERNAME=root
SET DB_PASSWORD=12345678

SET MVN=C:\Users\Welcome\maven\apache-maven-3.9.6\bin\mvn.cmd

echo ============================================================
echo  Starting Tamil Cinema Battle Backend...
echo  Backend will be available at: http://localhost:8080
echo  Make sure MySQL is running on port 3306
echo ============================================================

cd /d "%~dp0"
cmd /c "%MVN%" spring-boot:run
