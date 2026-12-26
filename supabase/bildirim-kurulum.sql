-- Zam's bildirimleri: kurulum (bir kez çalıştır; tekrar çalıştırmak da zararsız)
-- Hiçbir veriyi silmez. Sadece yeni tablolar ve dakikalık zamanlayıcı oluşturur.

-- 1) Bildirim anahtarları ve zamanlayıcı şifresi (sadece sunucu kodu okuyabilir)
create table if not exists public.push_config (
  id int primary key check (id = 1),
  public_key text,
  private_key text,
  cron_secret text not null
);
insert into public.push_config (id, cron_secret)
values (1, replace(gen_random_uuid()::text || gen_random_uuid()::text, '-', ''))
on conflict (id) do nothing;

-- 2) Bildirim açılan cihazlar
create table if not exists public.push_subs (
  endpoint text primary key,
  user_id uuid not null references auth.users(id) on delete cascade,
  p256dh text not null,
  auth text not null,
  device text,
  updated_at timestamptz not null default now()
);
create index if not exists push_subs_user_idx on public.push_subs (user_id);

-- 3) Gönderilen bildirimler (aynısı iki kez gitmesin; 3 günden eskiler kendiliğinden temizlenir)
create table if not exists public.push_log (
  user_id uuid not null references auth.users(id) on delete cascade,
  key text not null,
  sent_at timestamptz not null default now(),
  primary key (user_id, key)
);

-- Uygulamadan kimse bu tablolara doğrudan erişemesin; sadece sunucu kodu.
alter table public.push_config enable row level security;
alter table public.push_subs  enable row level security;
alter table public.push_log   enable row level security;

-- 4) Her dakika sunucu kodunu çalıştıran zamanlayıcı
create extension if not exists pg_cron;
create extension if not exists pg_net;

select cron.schedule(
  'zams-bildirim',
  '* * * * *',
  $$
  select net.http_post(
    url := 'https://qskjkfldmdgjrugfduoh.supabase.co/functions/v1/bildirim',
    headers := jsonb_build_object(
      'Content-Type', 'application/json',
      'x-cron-secret', (select cron_secret from public.push_config where id = 1)
    ),
    body := '{"action":"run"}'::jsonb,
    timeout_milliseconds := 20000
  );
  $$
);
