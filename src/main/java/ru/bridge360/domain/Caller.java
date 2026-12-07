package ru.bridge360.domain;

public record Caller(Role role, Long companyId) {

    public static Caller recruiter() {
        return new Caller(Role.RECRUITER, null);
    }

    public static Caller company(long companyId) {
        return new Caller(Role.COMPANY, companyId);
    }

    public boolean isRecruiter() {
        return role == Role.RECRUITER;
    }

    public boolean isCompany() {
        return role == Role.COMPANY;
    }
}
