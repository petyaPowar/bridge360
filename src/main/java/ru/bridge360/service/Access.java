package ru.bridge360.service;

import ru.bridge360.domain.Caller;
import ru.bridge360.domain.Role;
import ru.bridge360.domain.Vacancy;
import ru.bridge360.http.ApiException;

final class Access {

    private Access() {
    }

    static void requireRole(Caller caller, Role role) {
        if (caller.role() != role) {
            throw ApiException.forbidden("Операция доступна только роли " + role.code());
        }
    }

    static void requireVacancyAccess(Caller caller, Vacancy vacancy) {
        if (caller.isCompany() && vacancy.companyId() != caller.companyId()) {
            throw ApiException.forbidden("Вакансия " + vacancy.id() + " принадлежит другой компании");
        }
    }
}
