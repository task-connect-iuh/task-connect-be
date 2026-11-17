package vn.taskconnect.auth.service;

import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Optional;
import java.util.UUID;
import java.util.stream.Collectors;
import org.springframework.stereotype.Service;
import vn.taskconnect.auth.api.AuthFacade;
import vn.taskconnect.auth.api.dto.AccountSummary;
import vn.taskconnect.auth.entity.AuthAccountRole;
import vn.taskconnect.auth.repository.AuthAccountRepository;
import vn.taskconnect.auth.repository.AuthAccountRoleRepository;
import vn.taskconnect.auth.repository.AuthRefreshTokenRepository;

@Service
class AuthFacadeImpl implements AuthFacade {

    private final AuthAccountRepository accountRepository;
    private final AuthAccountRoleRepository accountRoleRepository;
    private final AuthRefreshTokenRepository refreshTokenRepository;
    private final Clock clock;

    AuthFacadeImpl(AuthAccountRepository accountRepository, AuthAccountRoleRepository accountRoleRepository,
            AuthRefreshTokenRepository refreshTokenRepository, Clock clock) {
        this.accountRepository = accountRepository;
        this.accountRoleRepository = accountRoleRepository;
        this.refreshTokenRepository = refreshTokenRepository;
        this.clock = clock;
    }

    @Override
    public boolean isSessionActive(UUID accountId, UUID sessionId) {
        return refreshTokenRepository.existsByAccountIdAndSessionIdAndRevokedAtIsNullAndExpiresAtAfter(
                accountId, sessionId, clock.instant());
    }

    @Override
    public Optional<AccountSummary> findAccount(UUID accountId) {
        return accountRepository.findById(accountId)
                .map(account -> new AccountSummary(
                        account.getId(),
                        account.getEmail(),
                        account.getPhone(),
                        account.getStatus(),
                        accountRoleRepository.findByAccountId(accountId).stream()
                                .map(AuthAccountRole::getRole)
                                .collect(Collectors.toCollection(LinkedHashSet::new))));
    }

    @Override
    public List<Instant> listAccountCreatedTimestamps(Instant from, Instant to) {
        return accountRepository.findCreatedAtByCreatedAtBetween(from, to);
    }
}
