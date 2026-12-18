#!/usr/bin/env bash
# Foydalanish:
#   backup.sh schedule   - har kuni BACKUP_TIME (HH:MM, Toshkent vaqti) da backup (standart)
#   backup.sh now        - hozir bitta backup
#   backup.sh restore F  - F faylidan bazani tiklash (.part00, .part01... bo'lsa, birinchisini bering)
set -euo pipefail

: "${PGHOST:=db}"
: "${PGUSER:?PGUSER kerak}"
: "${PGPASSWORD:?PGPASSWORD kerak}"
: "${PGDATABASE:?PGDATABASE kerak}"
export PGHOST PGUSER PGPASSWORD PGDATABASE

BACKUP_DIR="${BACKUP_DIR:-/backups}"
BACKUP_TIME="${BACKUP_TIME:-03:00}"
BACKUP_KEEP_DAYS="${BACKUP_KEEP_DAYS:-14}"
BACKUP_PASSPHRASE="${BACKUP_PASSPHRASE:-}"
TG_TOKEN="${BACKUP_TELEGRAM_BOT_TOKEN:-}"
TG_CHAT="${BACKUP_TELEGRAM_CHAT_ID:-}"
TG_API="${BACKUP_TELEGRAM_API:-https://api.telegram.org}"
# Telegram bot 50 MB gacha fayl qabul qiladi, zaxira bilan 45 MB bo'laklar
PART_SIZE="${BACKUP_PART_SIZE:-45M}"
LABEL="${BACKUP_LABEL:-Examaker}"

log() { echo "[backup $(date '+%F %T')] $*"; }

tg_message() {
  [[ -n "$TG_TOKEN" && -n "$TG_CHAT" ]] || return 0
  curl -sS --max-time 60 -o /dev/null -w '%{http_code}' \
    --form-string "chat_id=$TG_CHAT" --form-string "text=$1" \
    "$TG_API/bot$TG_TOKEN/sendMessage" | grep -q '^200$' || log "Telegram xabari yuborilmadi"
}

tg_document() {  # $1 = fayl, $2 = izoh
  local code
  for attempt in 1 2 3; do
    code=$(curl -sS --max-time 600 -o /tmp/tg-resp -w '%{http_code}' \
      --form-string "chat_id=$TG_CHAT" --form-string "caption=$2" \
      -F "document=@$1" "$TG_API/bot$TG_TOKEN/sendDocument" || true)
    [[ "$code" == "200" ]] && return 0
    log "Telegram'ga yuborishda xato (HTTP $code), urinish $attempt: $(head -c 300 /tmp/tg-resp 2>/dev/null || true)"
    sleep $((attempt * 10))
  done
  return 1
}

run_backup() {
  mkdir -p "$BACKUP_DIR"
  local stamp name file
  stamp=$(date '+%Y-%m-%d_%H-%M')
  name="${PGDATABASE}_${stamp}.dump.gz"
  log "Backup boshlandi: $PGDATABASE"

  # -Fc o'zi siqadi, lekin gzip bilan ham yaxshi va tiklashda bir xil
  if [[ -n "$BACKUP_PASSPHRASE" ]]; then
    name="${name}.enc"
    file="$BACKUP_DIR/$name"
    pg_dump -Fc --no-owner --no-acl | gzip -6 \
      | openssl enc -aes-256-cbc -pbkdf2 -iter 200000 -salt -pass env:BACKUP_PASSPHRASE > "$file.tmp"
  else
    file="$BACKUP_DIR/$name"
    pg_dump -Fc --no-owner --no-acl | gzip -6 > "$file.tmp"
  fi
  mv "$file.tmp" "$file"
  local size; size=$(du -h "$file" | cut -f1)
  log "Tayyor: $file ($size)"

  # Eski lokal nusxalarni o'chirish
  find "$BACKUP_DIR" -maxdepth 1 -type f -name "${PGDATABASE}_*" -mtime "+$BACKUP_KEEP_DAYS" -print -delete || true

  if [[ -z "$TG_TOKEN" || -z "$TG_CHAT" ]]; then
    log "Telegram sozlanmagan, faqat lokal nusxa saqlandi"
    return 0
  fi

  local tmpd; tmpd=$(mktemp -d)
  split -b "$PART_SIZE" -d -a 2 "$file" "$tmpd/$name.part"
  local parts=("$tmpd"/*)
  local total=${#parts[@]} i=0 ok=1
  for p in "${parts[@]}"; do
    i=$((i + 1))
    local send="$p"
    if [[ $total -eq 1 ]]; then send="$tmpd/$name"; mv "$p" "$send"; fi
    local caption="🗄 $LABEL backup $stamp · $size"
    [[ $total -gt 1 ]] && caption="$caption · qism $i/$total"
    tg_document "$send" "$caption" || ok=0
  done
  rm -rf "$tmpd"
  if [[ $ok -eq 1 ]]; then
    log "Telegram'ga yuborildi ($total qism)"
  else
    log "Telegram'ga yuborib bo'lmadi, lokal nusxa: $file"
    tg_message "⚠️ $LABEL backup $stamp Telegram'ga to'liq yuborilmadi. Serverdagi nusxa: $file"
    return 1
  fi
}

seconds_until() {  # HH:MM gacha necha soniya
  local now target
  now=$(date +%s)
  target=$(date -d "today $1" +%s)
  (( target <= now )) && target=$(date -d "tomorrow $1" +%s)
  echo $((target - now))
}

run_restore() {
  local src="${1:?restore uchun fayl kerak}" tmp
  tmp=$(mktemp)
  if [[ "$src" == *.part00 ]]; then
    log "Bo'laklar birlashtirilmoqda: ${src%.part00}.part*"
    cat "${src%.part00}".part* > "$tmp"
    src="${src%.part00}"
  else
    cat "$src" > "$tmp"
  fi
  if [[ "$src" == *.enc ]]; then
    [[ -n "$BACKUP_PASSPHRASE" ]] || { log "Shifrlangan fayl: BACKUP_PASSPHRASE kerak"; exit 1; }
    openssl enc -d -aes-256-cbc -pbkdf2 -iter 200000 -pass env:BACKUP_PASSPHRASE < "$tmp" | gunzip > "$tmp.dump"
  else
    gunzip < "$tmp" > "$tmp.dump"
  fi
  log "Bazaga yuklanmoqda: $PGDATABASE (mavjud jadvallar almashtiriladi)"
  pg_restore --clean --if-exists --no-owner --no-acl -d "$PGDATABASE" "$tmp.dump"
  rm -f "$tmp" "$tmp.dump"
  log "Tiklandi"
}

case "${1:-schedule}" in
  restore)
    run_restore "${2:-}" ;;
  now)
    run_backup ;;
  schedule)
    log "Har kuni $BACKUP_TIME da backup olinadi (TZ=${TZ:-UTC})"
    while true; do
      sleep "$(seconds_until "$BACKUP_TIME")"
      run_backup || log "Backup xato bilan tugadi"
      sleep 61
    done ;;
  *)
    echo "Foydalanish: backup.sh [schedule|now|restore FAYL]"; exit 2 ;;
esac
