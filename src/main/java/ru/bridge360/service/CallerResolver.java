package ru.bridge360.service;

import ru.bridge360.db.Database;
import ru.bridge360.domain.Caller;
import ru.bridge360.domain.Role;
import ru.bridge360.http.ApiException;
import ru.bridge360.repository.CompanyRepository;

public final class CallerResolver {

    private final Database db;
    private final CompanyRepository companies;

    public CallerResolver(Database db, CompanyRepository companies) {
        this.db = db;
        this.companies = companies;
    }

    public Caller resolve(String roleHeader, String companyHeader) {
        if (roleHeader == null || roleHeader.isBlank()) {
            throw ApiException.badRequest("Не указан заголовок X-Role (recruiter или company)");
        }
        Role role = Role.fromCode(roleHeader.strip())
                .orElseThrow(() -> ApiException.badRequest("Неизвестная роль в X-Role: " + roleHeader
                        + ". Допустимые значения: recruiter, company"));
        if (role == Role.RECRUITER) {
            return Caller.recruiter();
        }
        if (companyHeader == null || companyHeader.isBlank()) {
            throw ApiException.badRequest("Для роли company обязателен заголовок X-Company-Id");
        }
        String raw = companyHeader.strip();
        if (!raw.matches("[1-9][0-9]{0,17}")) {
            throw ApiException.badRequest("X-Company-Id должен быть положительным целым числом");
        }
        long companyId = Long.parseLong(raw);
        boolean exists = db.inTransaction(connection -> companies.exists(connection, companyId));
        if (!exists) {
            throw ApiException.forbidden("Компания " + companyId + " не найдена среди тестовых компаний");
        }
        return Caller.company(companyId);
    }
}
