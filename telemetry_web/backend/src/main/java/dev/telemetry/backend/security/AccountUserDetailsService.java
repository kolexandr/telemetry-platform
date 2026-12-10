package dev.telemetry.backend.security;

import dev.telemetry.backend.account.Emails;
import dev.telemetry.backend.account.UserAccountRepository;
import org.springframework.security.core.userdetails.UserDetails;
import org.springframework.security.core.userdetails.UserDetailsService;
import org.springframework.security.core.userdetails.UsernameNotFoundException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AccountUserDetailsService implements UserDetailsService {

	private final UserAccountRepository users;

	public AccountUserDetailsService(UserAccountRepository users) {
		this.users = users;
	}

	@Override
	@Transactional(readOnly = true)
	public UserDetails loadUserByUsername(String email) {
		return users.findByEmail(Emails.normalize(email))
			.map(AccountPrincipal::from)
			.orElseThrow(() -> new UsernameNotFoundException("Unknown email"));
	}
}
