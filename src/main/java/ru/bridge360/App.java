package ru.bridge360;

import ru.bridge360.api.Routes;
import ru.bridge360.db.Database;
import ru.bridge360.http.HttpApi;
import ru.bridge360.repository.AnalyticsRepository;
import ru.bridge360.repository.ApplicationRepository;
import ru.bridge360.repository.CandidateRepository;
import ru.bridge360.repository.ChecklistRepository;
import ru.bridge360.repository.CompanyRepository;
import ru.bridge360.repository.HistoryRepository;
import ru.bridge360.repository.VacancyRepository;
import ru.bridge360.service.AnalyticsService;
import ru.bridge360.service.ApplicationService;
import ru.bridge360.service.CallerResolver;
import ru.bridge360.service.CandidateService;
import ru.bridge360.service.ChecklistService;
import ru.bridge360.service.MatchingService;
import ru.bridge360.service.VacancyService;

import java.io.IOException;
import java.time.Clock;
import java.util.logging.Logger;

public final class App implements AutoCloseable {

    private static final Logger LOG = Logger.getLogger(App.class.getName());

    private final Database db;
    private final HttpApi api;

    private App(Database db, HttpApi api) {
        this.db = db;
        this.api = api;
    }

    public static App start(String jdbcUrl, int port) throws IOException {
        Database db = new Database(jdbcUrl);
        db.migrate();
        VacancyRepository vacancyRepository = new VacancyRepository();
        CandidateRepository candidateRepository = new CandidateRepository();
        ApplicationRepository applicationRepository = new ApplicationRepository();
        ChecklistRepository checklistRepository = new ChecklistRepository();
        Routes routes = new Routes(
                new VacancyService(db, vacancyRepository, applicationRepository),
                new CandidateService(db, candidateRepository),
                new MatchingService(db, vacancyRepository, candidateRepository),
                new ApplicationService(db, vacancyRepository, candidateRepository, applicationRepository,
                        new HistoryRepository(), checklistRepository, Clock.systemUTC()),
                new ChecklistService(db, applicationRepository, checklistRepository),
                new AnalyticsService(db, new AnalyticsRepository()));
        CallerResolver callerResolver = new CallerResolver(db, new CompanyRepository());
        HttpApi api = new HttpApi(routes.router(), exchange -> callerResolver.resolve(
                exchange.getRequestHeaders().getFirst("X-Role"),
                exchange.getRequestHeaders().getFirst("X-Company-Id")));
        api.start(port);
        return new App(db, api);
    }

    public int port() {
        return api.port();
    }

    @Override
    public void close() {
        api.stop();
        db.close();
    }

    public static void main(String[] args) throws IOException {
        int port = Integer.parseInt(System.getenv().getOrDefault("BRIDGE360_PORT", "8080"));
        String dbPath = System.getenv().getOrDefault("BRIDGE360_DB_PATH", "./data/bridge360");
        App app = start(Database.fileUrl(dbPath), port);
        Runtime.getRuntime().addShutdownHook(new Thread(app::close));
        LOG.info("Bridge360 started on port " + app.port() + ", database " + dbPath);
    }
}
