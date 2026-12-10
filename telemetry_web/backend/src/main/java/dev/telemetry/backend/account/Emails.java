package dev.telemetry.backend.account;

import java.util.Locale;

public final class Emails {

	private Emails() {
	}

	public static String normalize(String email) {
		return email == null ? "" : email.strip().toLowerCase(Locale.ROOT);
	}
}
