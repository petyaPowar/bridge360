#!/usr/bin/env bash
set -euo pipefail

cd "$(dirname "$0")/.."

PORT="${BRIDGE360_PORT:-8080}"
DB_DIR="./data/demo"
BASE="http://localhost:${PORT}"
JAR="target/bridge360.jar"
LOG="./data/demo-server.log"

if [[ ! -f "$JAR" ]]; then
  echo "Не найден $JAR. Сначала выполните: mvn package" >&2
  exit 1
fi

SERVER_PID=""

start_server() {
  BRIDGE360_PORT="$PORT" BRIDGE360_DB_PATH="$DB_DIR/bridge360" java -jar "$JAR" >>"$LOG" 2>&1 &
  SERVER_PID=$!
  for _ in $(seq 1 50); do
    if ! kill -0 "$SERVER_PID" 2>/dev/null; then
      break
    fi
    if curl -s "$BASE/api/vacancies" 2>/dev/null | grep -q "X-Role"; then
      return
    fi
    sleep 0.2
  done
  echo "Сервис не запустился (порт $PORT занят?), см. $LOG" >&2
  exit 1
}

stop_server() {
  if [[ -n "$SERVER_PID" ]]; then
    kill "$SERVER_PID" 2>/dev/null || true
    wait "$SERVER_PID" 2>/dev/null || true
    SERVER_PID=""
  fi
}

trap stop_server EXIT

section() {
  printf '\n==================== %s ====================\n' "$1"
}

call() {
  local title="$1" method="$2" path="$3" role="$4" body="${5-}"
  local args=(-s -X "$method" "$BASE$path")
  local shown="curl -X $method $BASE$path"
  case "$role" in
    recruiter) args+=(-H "X-Role: recruiter"); shown+=" -H 'X-Role: recruiter'" ;;
    c1) args+=(-H "X-Role: company" -H "X-Company-Id: 1"); shown+=" -H 'X-Role: company' -H 'X-Company-Id: 1'" ;;
    c2) args+=(-H "X-Role: company" -H "X-Company-Id: 2"); shown+=" -H 'X-Role: company' -H 'X-Company-Id: 2'" ;;
    c99) args+=(-H "X-Role: company" -H "X-Company-Id: 99"); shown+=" -H 'X-Role: company' -H 'X-Company-Id: 99'" ;;
    none) ;;
  esac
  if [[ -n "$body" ]]; then
    args+=(-H "Content-Type: application/json" -d "$body")
    shown+=" -H 'Content-Type: application/json' -d '$body'"
  fi
  printf '\n--- %s\n$ %s\n' "$title" "$shown"
  curl "${args[@]}" -w '\nHTTP %{http_code}\n'
}

rm -rf "$DB_DIR"
mkdir -p "$DB_DIR"
: >"$LOG"
start_server

section "1. Создание вакансий и кандидатов, проверка обязательных полей"
call "V1: компания C1 создаёт вакансию" POST /api/vacancies c1 \
  '{"title":"Java-разработчик","specialization":"Java","min_experience_years":3,"salary_budget_max":200000}'
call "V2: компания C2 создаёт вакансию" POST /api/vacancies c2 \
  '{"title":"QA-инженер","specialization":"QA","min_experience_years":2,"salary_budget_max":150000}'
call "K1: рекрутер создаёт кандидата" POST /api/candidates recruiter \
  '{"name":"Иван","specialization":"Java","experience_years":4,"salary_expectation":180000}'
call "K2" POST /api/candidates recruiter \
  '{"name":"Анна","specialization":"Java","experience_years":1,"salary_expectation":190000}'
call "K3" POST /api/candidates recruiter \
  '{"name":"Олег","specialization":"QA","experience_years":1,"salary_expectation":230000}'
call "Карточка вакансии V1 для компании C1" GET /api/vacancies/1 c1
call "Карточка кандидата K1 для рекрутера" GET /api/candidates/1 recruiter
call "Вакансия с ошибочными полями отклоняется" POST /api/vacancies c1 \
  '{"title":"","specialization":"Java","min_experience_years":-1,"salary_budget_max":0}'
call "Кандидат без обязательных полей отклоняется" POST /api/candidates recruiter \
  '{"name":"Пётр","experience_years":2.5}'

section "2. Подбор по вакансиям V1 и V2"
call "Подбор для V1: ожидается K1=3, K2=2, K3=0" GET /api/vacancies/1/matches recruiter
call "Подбор для V2: ожидается K1=1, K3=1, K2=0" GET /api/vacancies/2/matches recruiter

section "3. Предложение кандидатуры"
call "Рекрутер предлагает K1 на V1" POST /api/applications recruiter '{"vacancy_id":1,"candidate_id":1}'
call "Компания C1 видит предложения по V1" GET /api/vacancies/1/applications c1

section "4. Отклонение предложения"
call "Отклонение без причины" POST /api/applications/1/reject c1 '{"reason":"  "}'
call "Отклонение с причиной" POST /api/applications/1/reject c1 '{"reason":"Нет опыта работы с Kafka"}'
call "История кандидатуры 1" GET /api/applications/1/history c1

section "5. Недопустимый переход"
call "Рекрутер предлагает K2 на V1" POST /api/applications recruiter '{"vacancy_id":1,"candidate_id":2}'
call "Подтверждение офера из proposed" POST /api/applications/2/confirm-offer c1
call "История кандидатуры 2 не изменилась" GET /api/applications/2/history recruiter

section "6. Принятие и подтверждение офера"
call "C1 принимает кандидатуру 2" POST /api/applications/2/accept c1
call "C1 подтверждает офер" POST /api/applications/2/confirm-offer c1
call "Повторное подтверждение офера" POST /api/applications/2/confirm-offer c1
call "История кандидатуры 2" GET /api/applications/2/history c1

section "7. Работа с чек-листом"
call "Чек-лист кандидатуры 2" GET /api/applications/2/checklist recruiter
call "Отметка пункта 2 (виза)" POST /api/applications/2/checklist/2/complete recruiter
call "Повторная отметка пункта 2" POST /api/applications/2/checklist/2/complete recruiter
call "Чек-лист после отметок: по-прежнему четыре пункта" GET /api/applications/2/checklist recruiter

section "9. Раннее закрытие вакансии"
call "Закрытие V1 без кандидатуры started" POST /api/vacancies/1/close recruiter

section "8. Выход на работу и закрытие вакансии"
call "Рекрутер предлагает K3 на V1 (останется в proposed)" POST /api/applications recruiter \
  '{"vacancy_id":1,"candidate_id":3}'
call "Выход на работу по кандидатуре 2" POST /api/applications/2/start recruiter
call "Закрытие V1" POST /api/vacancies/1/close recruiter
call "Новый кандидат K4" POST /api/candidates recruiter \
  '{"name":"Мария","specialization":"Java","experience_years":5,"salary_expectation":195000}'
call "Предложение K4 на закрытую V1" POST /api/applications recruiter '{"vacancy_id":1,"candidate_id":4}'
call "Переход кандидатуры 3 после закрытия V1" POST /api/applications/3/accept c1
call "Статусы кандидатур V1 не изменились" GET /api/vacancies/1/applications recruiter
call "Отметка пункта 3 (жильё) после закрытия V1" POST /api/applications/2/checklist/3/complete recruiter

section "10. Доступ другой компании и чужой роли"
call "C2 запрашивает вакансию V1" GET /api/vacancies/1 c2
call "C2 запрашивает предложения по V1" GET /api/vacancies/1/applications c2
call "C2 видит только свои вакансии" GET /api/vacancies c2
call "C2 запрашивает карточку K1, которого ей не предлагали" GET /api/candidates/1 c2
call "C1 запрашивает карточку K1, предложенного ей" GET /api/candidates/1 c1
call "Рекрутер предлагает K3 на V2" POST /api/applications recruiter '{"vacancy_id":2,"candidate_id":3}'
call "Рекрутер пытается принять предложение за компанию" POST /api/applications/4/accept recruiter
call "C1 пытается принять предложение по вакансии C2" POST /api/applications/4/accept c1
call "C1 пытается смотреть историю кандидатуры по вакансии C2" GET /api/applications/4/history c1
call "Компания пытается предложить кандидата" POST /api/applications c2 '{"vacancy_id":2,"candidate_id":1}'
call "Компания пытается открыть чек-лист" GET /api/applications/2/checklist c1
call "Компания пытается отметить выход на работу" POST /api/applications/4/start c2
call "Запрос без роли" GET /api/vacancies none
call "Несуществующая компания" GET /api/vacancies c99

section "11. Некорректные и повторные запросы"
call "Повторное предложение K3 на V2" POST /api/applications recruiter '{"vacancy_id":2,"candidate_id":3}'
call "Предложение на несуществующую вакансию" POST /api/applications recruiter '{"vacancy_id":99,"candidate_id":1}'
call "Ошибочный тип поля" POST /api/applications recruiter '{"vacancy_id":"2","candidate_id":1}'
call "Тело не JSON" POST /api/candidates recruiter '{"name":"Пётр"'
call "Предложения по V2: дубликата нет" GET /api/vacancies/2/applications c2

section "12. Сводная аналитика"
call "Сводка рекрутера" GET /api/analytics/summary recruiter
call "Сводка компании C1" GET /api/analytics/summary c1
call "Сводка компании C2" GET /api/analytics/summary c2

section "Доп. 1. Выгрузка кандидатур V1 в CSV"
call "CSV по V1" GET /api/vacancies/1/applications/export recruiter

section "Доп. 2. Количество кандидатур по вакансиям"
call "Рекрутер" GET /api/analytics/vacancies recruiter
call "Компания C2" GET /api/analytics/vacancies c2

section "12. Перезапуск сервиса"
stop_server
echo "Сервис остановлен"
start_server
echo "Сервис запущен заново на той же базе $DB_DIR"
call "V1 после перезапуска" GET /api/vacancies/1 recruiter
call "Кандидатуры V1 после перезапуска" GET /api/vacancies/1/applications recruiter
call "История кандидатуры 1 после перезапуска" GET /api/applications/1/history recruiter
call "История кандидатуры 2 после перезапуска" GET /api/applications/2/history recruiter
call "Чек-лист кандидатуры 2 после перезапуска" GET /api/applications/2/checklist recruiter
call "Сводка рекрутера после перезапуска" GET /api/analytics/summary recruiter
