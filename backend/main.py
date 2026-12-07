import os
import sqlite3
import secrets
from contextlib import contextmanager
from fastapi import FastAPI, HTTPException, Header
from fastapi.middleware.cors import CORSMiddleware
from pydantic import BaseModel, Field

DB = os.getenv("SCHOOL_DB", "school.db")
ADMIN_USERNAME = os.getenv("ADMIN_USERNAME", "schooladmin")
ADMIN_PASSWORD = os.getenv("ADMIN_PASSWORD", "ChangeThisNow!")
ADMIN_TOKEN = os.getenv("ADMIN_TOKEN") or secrets.token_urlsafe(32)

app = FastAPI(title="Madrasti School API", version="0.1.0")
app.add_middleware(CORSMiddleware, allow_origins=["*"], allow_methods=["*"], allow_headers=["*"])

@contextmanager
def db():
    con = sqlite3.connect(DB)
    con.row_factory = sqlite3.Row
    try:
        yield con
        con.commit()
    finally:
        con.close()

def init_db():
    with db() as c:
        c.executescript("""
        CREATE TABLE IF NOT EXISTS students(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          name TEXT NOT NULL,
          class_name TEXT NOT NULL,
          section TEXT DEFAULT '',
          created_at TEXT DEFAULT CURRENT_TIMESTAMP
        );
        CREATE TABLE IF NOT EXISTS grades(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          student_id INTEGER NOT NULL REFERENCES students(id) ON DELETE CASCADE,
          subject TEXT NOT NULL,
          term TEXT NOT NULL DEFAULT 'الفصل الأول',
          score REAL NOT NULL CHECK(score >= 0),
          max_score REAL NOT NULL DEFAULT 100 CHECK(max_score > 0),
          updated_at TEXT DEFAULT CURRENT_TIMESTAMP
        );
        CREATE TABLE IF NOT EXISTS audit_logs(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          student_id INTEGER NOT NULL,
          subject TEXT NOT NULL,
          old_score REAL,
          new_score REAL NOT NULL,
          actor TEXT NOT NULL,
          changed_at TEXT DEFAULT CURRENT_TIMESTAMP
        );
        """)

init_db()

class LoginIn(BaseModel):
    username: str
    password: str

class StudentIn(BaseModel):
    name: str = Field(min_length=2, max_length=120)
    class_name: str = Field(min_length=1, max_length=80)
    section: str = ""

class GradeIn(BaseModel):
    subject: str = Field(min_length=1, max_length=80)
    term: str = "الفصل الأول"
    score: float = Field(ge=0)
    max_score: float = Field(default=100, gt=0)

def require_admin(authorization: str | None):
    if not authorization or authorization != f"Bearer {ADMIN_TOKEN}":
        raise HTTPException(401, "غير مصرح. سجّل دخول الإدارة أولاً.")

@app.get("/")
def home():
    return {"app": "مدرستي", "status": "ok"}

@app.post("/api/admin/login")
def login(data: LoginIn):
    if not (secrets.compare_digest(data.username, ADMIN_USERNAME) and
            secrets.compare_digest(data.password, ADMIN_PASSWORD)):
        raise HTTPException(401, "اسم المستخدم أو كلمة المرور غير صحيحة")
    return {"token": ADMIN_TOKEN, "username": ADMIN_USERNAME}

@app.get("/api/classes")
def classes():
    with db() as c:
        rows = c.execute("SELECT DISTINCT class_name FROM students ORDER BY class_name").fetchall()
    return [r["class_name"] for r in rows]

@app.get("/api/students/search")
def search_students(name: str, class_name: str):
    # Public lookup as explicitly selected by the owner.
    with db() as c:
        rows = c.execute("""
          SELECT id, name, class_name, section FROM students
          WHERE name LIKE ? AND class_name = ? ORDER BY name LIMIT 30
        """, (f"%{name.strip()}%", class_name.strip())).fetchall()
    return [dict(r) for r in rows]

@app.get("/api/students/{student_id}")
def student_profile(student_id: int):
    with db() as c:
        student = c.execute("SELECT id,name,class_name,section FROM students WHERE id=?", (student_id,)).fetchone()
        if not student:
            raise HTTPException(404, "الطالب غير موجود")
        grades = c.execute("""
          SELECT subject,term,score,max_score,updated_at FROM grades
          WHERE student_id=? ORDER BY term,subject
        """, (student_id,)).fetchall()
    return {"student": dict(student), "grades": [dict(g) for g in grades]}

@app.post("/api/admin/students")
def add_student(data: StudentIn, authorization: str | None = Header(default=None)):
    require_admin(authorization)
    with db() as c:
        cur = c.execute("INSERT INTO students(name,class_name,section) VALUES(?,?,?)",
                        (data.name.strip(), data.class_name.strip(), data.section.strip()))
        return {"id": cur.lastrowid, "message": "تمت إضافة الطالب"}

@app.post("/api/admin/students/{student_id}/grades")
def upsert_grade(student_id: int, data: GradeIn, authorization: str | None = Header(default=None)):
    require_admin(authorization)
    if data.score > data.max_score:
        raise HTTPException(400, "الدرجة لا يمكن أن تتجاوز الدرجة النهائية")
    with db() as c:
        if not c.execute("SELECT id FROM students WHERE id=?", (student_id,)).fetchone():
            raise HTTPException(404, "الطالب غير موجود")
        old = c.execute("SELECT score FROM grades WHERE student_id=? AND subject=? AND term=?",
                        (student_id, data.subject, data.term)).fetchone()
        if old:
            c.execute("""UPDATE grades SET score=?,max_score=?,updated_at=CURRENT_TIMESTAMP
                         WHERE student_id=? AND subject=? AND term=?""",
                      (data.score, data.max_score, student_id, data.subject, data.term))
            old_score = old["score"]
        else:
            c.execute("""INSERT INTO grades(student_id,subject,term,score,max_score)
                         VALUES(?,?,?,?,?)""",
                      (student_id, data.subject, data.term, data.score, data.max_score))
            old_score = None
        c.execute("""INSERT INTO audit_logs(student_id,subject,old_score,new_score,actor)
                     VALUES(?,?,?,?,?)""",
                  (student_id, data.subject, old_score, data.score, ADMIN_USERNAME))
    return {"message": "تم حفظ الدرجة وتسجيل التعديل"}

@app.get("/api/admin/audit")
def audit(authorization: str | None = Header(default=None)):
    require_admin(authorization)
    with db() as c:
        rows = c.execute("SELECT * FROM audit_logs ORDER BY changed_at DESC LIMIT 200").fetchall()
    return [dict(r) for r in rows]
