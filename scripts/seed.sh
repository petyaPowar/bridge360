#!/usr/bin/env bash
set -euo pipefail

BASE="${BASE_URL:-http://localhost:8080}"

post() {
  local path="$1" body="$2"
  shift 2
  curl -s -X POST "$BASE$path" -H "Content-Type: application/json" "$@" -d "$body" -w '\nHTTP %{http_code}\n'
}

post /api/vacancies '{"title":"Java-разработчик","specialization":"Java","min_experience_years":3,"salary_budget_max":200000}' \
  -H "X-Role: company" -H "X-Company-Id: 1"
post /api/vacancies '{"title":"QA-инженер","specialization":"QA","min_experience_years":2,"salary_budget_max":150000}' \
  -H "X-Role: company" -H "X-Company-Id: 2"
post /api/candidates '{"name":"Иван","specialization":"Java","experience_years":4,"salary_expectation":180000}' \
  -H "X-Role: recruiter"
post /api/candidates '{"name":"Анна","specialization":"Java","experience_years":1,"salary_expectation":190000}' \
  -H "X-Role: recruiter"
post /api/candidates '{"name":"Олег","specialization":"QA","experience_years":1,"salary_expectation":230000}' \
  -H "X-Role: recruiter"
