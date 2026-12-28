package com.jiugeng.erp.iam;

import java.sql.Timestamp;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpStatus;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.server.ResponseStatusException;

/** A scoped delegate never receives an ERP login token or another user's identity. */
@Service
@Profile("!mock")
public class CodexDelegation {
    public record Delegate(String userId, String device, boolean development, boolean products, boolean selection, boolean selectionRead, boolean watch) {}
    private final JdbcClient jdbc;
    private final IamRepository repository;

    CodexDelegation(JdbcClient jdbc, IamRepository repository) {
        this.jdbc = jdbc;
        this.repository = repository;
    }

    private String session(AuthenticatedActor actor) {
        if (actor instanceof IamTypes.SessionPrincipal principal) return principal.tokenHash();
        throw new ResponseStatusException(HttpStatus.FORBIDDEN, "请使用 ERP 登录会话授权");
    }

    public Map<String,String> status(AuthenticatedActor actor) {
        return jdbc.sql("""
                SELECT device_hash, expires_at FROM iam_codex_pair
                WHERE actor_id=:actor AND session_hash=:session AND expires_at>:now
                """).param("actor", actor.userId()).param("session", session(actor)).param("now", Instant.now())
                .query((rs, n) -> Map.of("fingerprint",rs.getString(1).substring(0,10),
                    "expiresAt",rs.getTimestamp(2).toInstant().toString())).optional().orElseGet(Map::of);
    }

    @Transactional
    public Map<String,String> bind(AuthenticatedActor actor, String challenge) {
        if (challenge == null || !challenge.matches("JG-[a-f0-9]{64}"))
            throw new ResponseStatusException(HttpStatus.BAD_REQUEST, "请粘贴本次开发机提供的完整配对码");
        String device = challenge.substring(3);
        jdbc.sql("DELETE FROM iam_codex_pair WHERE device_hash=:device AND expires_at<=:now")
            .param("device", device).param("now",Instant.now()).update();
        if (jdbc.sql("SELECT COUNT(*) FROM iam_codex_pair WHERE device_hash=:device AND actor_id<>:actor")
                .param("device",device).param("actor",actor.userId()).query(Long.class).single()>0)
            throw new ResponseStatusException(HttpStatus.CONFLICT, "该开发机进程已配对其他账号，请先解除配对");
        revoke(actor);
        jdbc.sql("""
                INSERT INTO iam_codex_pair(actor_id,device_hash,session_hash,expires_at)
                  VALUES(:actor,:device,:session,:expires)
                """).param("actor", actor.userId()).param("device",device).param("session",session(actor))
                .param("expires",Timestamp.from(Instant.now().plus(Duration.ofHours(4)))).update();
        return status(actor);
    }

    @Transactional
    public void revoke(AuthenticatedActor actor) {
        jdbc.sql("DELETE FROM iam_codex_pair WHERE actor_id=:actor").param("actor", actor.userId()).update();
    }

    public Optional<Delegate> authenticate(String credential) {
        if (credential == null || !credential.matches("Codex [a-f0-9]{64}")) return Optional.empty();
        String device = IamService.hashToken(credential.substring(6));
        Instant now = Instant.now();
        record Pair(String actor, String session) {}
        return jdbc.sql("SELECT actor_id,session_hash FROM iam_codex_pair WHERE device_hash=:d AND expires_at>:now")
            .param("d",device).param("now",now).query((rs,n) -> new Pair(rs.getString(1),rs.getString(2))).optional()
            .flatMap(link -> repository.findActiveSession(link.session(),now)
                .filter(user -> user.userId().equals(link.actor()) && !user.mustChangePassword())
                .map(user -> new Delegate(user.userId(),device,
                    user.capabilities().containsAll(Set.of("development.read","development.write")),
                    user.capabilities().containsAll(Set.of("products.read","products.write")),
                    user.capabilities().containsAll(Set.of("selection.read","selection.write")),user.capabilities().contains("selection.read"),
                    user.capabilities().containsAll(Set.of("watch.read","watch.write")))))
            .filter(delegate -> delegate.development() || delegate.products() || delegate.selection() || delegate.watch());
    }
}
