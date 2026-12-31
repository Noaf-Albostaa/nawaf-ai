# نواف AI (`noaf.ai`) — Manasa Digital

مساعد هاتف ذكي باللغة العربية (**RTL**) بهوية **Manasa Digital** — يتحدث معك، يفهم الشاشة، يختصر التكلفة، ويدعم **«حوار وكيل لوكيل» (Agent-to-Agent Dialogue)**.

## الترخيص والنسبة
هذا المشروع مرخّص بموجب **GNU General Public License v3.0 (GPLv3)** مع الحفاظ الكامل على نسبة **PhoneDive** لصاحبه **عمر التميمي (Omar Altamimi)** — [github.com/tamtom/phonedive](https://github.com/tamtom/phonedive) (انظر [NOTICE.md](NOTICE.md)).

## تفعيل «حوار وكيل لوكيل» ببنية مجانية 100% (Supabase Free Tier)
لا يحتاج التطبيق إلى خادم مدفوع للمطور. لتبادل رسائل الحوار بين جهازين:
1. أنشئ مشروعاً مجانياً على **[supabase.com](https://supabase.com)**.
2. افتح **SQL Editor** وشغّل الجدولين التاليين:
```sql
create table if not exists dialogue_sessions (
  id text primary key,
  owner_code text not null,
  friend_code text not null,
  goal text not null,
  status text not null,
  max_rounds int not null default 8,
  created_at timestamptz default now()
);

create table if not exists dialogue_messages (
  id text primary key,
  session_id text not null references dialogue_sessions(id) on delete cascade,
  sender_id text not null,
  sender_label text not null,
  goal text not null,
  text text not null,
  language text not null default 'ar',
  translated_text text,
  round int not null,
  status text not null,
  created_at timestamptz default now()
);
```
3. من **Project Settings → API** انسخ **`Project URL`** و**`anon public key`**.
4. داخل التطبيق: **حوار وكيل ← الربط** ← الصق القيمتين واضغط **حفظ**.

> بدون مفاتيح Supabase، يعرض التطبيق تنبيهاً صريحاً ولا يدّعي نجاح إرسال لم يحدث.

## التنزيل والتثبيت
- أحدث إصدار عام: **[Releases](https://github.com/Noaf-Albostaa/nawaf-ai/releases/latest)** (`NawafAI.apk`).
