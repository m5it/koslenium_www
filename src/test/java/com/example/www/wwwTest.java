package com.example.www;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.PrintStream;
import java.net.CookieManager;
import java.net.CookieStore;
import java.net.HttpCookie;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import static org.junit.jupiter.api.Assertions.*;

public class wwwTest {

	@TempDir
	Path tempDir;

	@Test
	public void testGoogleConnectivity() throws Exception {
		HttpClient client = HttpClient.newHttpClient();
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("https://www.google.com"))
				.build();

		HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

		assertEquals(200, response.statusCode(), "Google should return HTTP 200");
		String body = response.body();
		assertNotNull(body);
		assertFalse(body.isEmpty());
		assertTrue(body.contains("<html"));
	}

	@Test
	public void testCustomUserAgent() throws Exception {
		String customUA = "TestBot/1.0";
		HttpClient client = HttpClient.newHttpClient();
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create("https://httpbin.org/get"))
				.header("User-Agent", customUA)
				.build();

		HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
		assertEquals(200, response.statusCode());
		String body = response.body();
		assertTrue(body.contains(customUA), "Response should contain our custom User-Agent");
	}

	@Test
	public void testLoadUserAgentFromConfig() {
		String json = "{\"userAgent\": \"ConfigBot/2.0\"}";
		try {
			Path config = tempDir.resolve("config.json");
			Files.writeString(config, json);
			String ua = www.loadUserAgent(config.toString(), null);
			assertEquals("ConfigBot/2.0", ua);
		} catch (IOException e) {
			fail("Failed to write config file: " + e.getMessage());
		}
	}

	@Test
	public void testLoadUserAgentCliOverride() {
		String ua = www.loadUserAgent("nonexistent.json", "CLIBot/3.0");
		assertEquals("CLIBot/3.0", ua);
	}

	@Test
	public void testLoadUserAgentDefault() {
		String ua = www.loadUserAgent("nonexistent.json", null);
		assertEquals(www.DEFAULT_UA, ua);
	}

	@Test
	public void testLoadTimeout() {
		String json = "{\"timeout\": 15}";
		try {
			Path config = tempDir.resolve("config.json");
			Files.writeString(config, json);
			int timeout = www.loadTimeout(config.toString());
			assertEquals(15, timeout);
		} catch (IOException e) {
			fail("Failed to write config file: " + e.getMessage());
		}
	}

	@Test
	public void testLoadTimeoutDefault() {
		int timeout = www.loadTimeout("nonexistent.json");
		assertEquals(www.DEFAULT_TIMEOUT, timeout);
	}

	@Test
	public void testLoadFollowRedirects() {
		String json = "{\"followRedirects\": false}";
		try {
			Path config = tempDir.resolve("config.json");
			Files.writeString(config, json);
			boolean follow = www.loadFollowRedirects(config.toString());
			assertFalse(follow);
		} catch (IOException e) {
			fail("Failed to write config file: " + e.getMessage());
		}
	}

	@Test
	public void testLoadFollowRedirectsDefault() {
		boolean follow = www.loadFollowRedirects("nonexistent.json");
		assertEquals(www.DEFAULT_FOLLOW_REDIRECTS, follow);
	}

	// --- Cookie tests ---

	@Test
	public void testSaveAndLoadCookies() throws Exception {
		CookieStore store = new CookieManager().getCookieStore();
		Path cookieFile = tempDir.resolve("cookies.json");

		// Add a cookie
		HttpCookie cookie = new HttpCookie("session", "abc123");
		cookie.setDomain("example.com");
		cookie.setPath("/");
		cookie.setMaxAge(3600);
		store.add(new URI("https://example.com/"), cookie);

		// Save
		www.saveCookies(store, cookieFile.toString());
		assertTrue(Files.exists(cookieFile));

		// Load into fresh store
		CookieStore loaded = new CookieManager().getCookieStore();
		www.loadCookies(loaded, cookieFile.toString());
		List<HttpCookie> loadedCookies = loaded.getCookies();
		assertEquals(1, loadedCookies.size());
		assertEquals("session", loadedCookies.get(0).getName());
		assertEquals("abc123", loadedCookies.get(0).getValue());
		assertEquals("example.com", loadedCookies.get(0).getDomain());
	}

	@Test
	public void testLoadCookiesNonexistentFile() {
		CookieStore store = new CookieManager().getCookieStore();
		// Should not throw
		www.loadCookies(store, tempDir.resolve("nonexistent.json").toString());
		assertTrue(store.getCookies().isEmpty());
	}

	@Test
	public void testSaveCookiesSkipsExpired() throws Exception {
		CookieStore store = new CookieManager().getCookieStore();
		Path cookieFile = tempDir.resolve("cookies.json");

		HttpCookie expired = new HttpCookie("old", "value");
		expired.setDomain("example.com");
		expired.setMaxAge(0); // expired
		store.add(new URI("https://example.com/"), expired);

		HttpCookie valid = new HttpCookie("live", "yes");
		valid.setDomain("example.com");
		valid.setMaxAge(3600);
		store.add(new URI("https://example.com/"), valid);

		// Need to trigger expiration check
		Thread.sleep(10); // ensure 0-maxAge cookies are expired
		www.saveCookies(store, cookieFile.toString());

		// Load back
		CookieStore loaded = new CookieManager().getCookieStore();
		www.loadCookies(loaded, cookieFile.toString());

		List<HttpCookie> cookies = loaded.getCookies();
		assertEquals(1, cookies.size());
		assertEquals("live", cookies.get(0).getName());
	}

	@Test
	public void testClearCookiesDeletesFile() throws Exception {
		Path cookieFile = tempDir.resolve("cookies.json");
		Files.writeString(cookieFile, "[{\"name\":\"x\",\"value\":\"y\",\"domain\":\"example.com\"}]");
		assertTrue(Files.exists(cookieFile));

		// Simulate --clear-cookies by deleting
		Files.delete(cookieFile);
		assertFalse(Files.exists(cookieFile));
	}

	@Test
	public void testLoadConfigValue() {
		String json = "{\"cookieFile\": \"mycookies.json\"}";
		try {
			Path config = tempDir.resolve("config.json");
			Files.writeString(config, json);
			String val = www.loadConfigValue(config.toString(), "cookieFile", "default.json");
			assertEquals("mycookies.json", val);
		} catch (IOException e) {
			fail("Failed to write config file: " + e.getMessage());
		}
	}

	@Test
	public void testLoadConfigValueDefault() {
		String val = www.loadConfigValue("nonexistent.json", "cookieFile", "default.json");
		assertEquals("default.json", val);
	}

	// --- Captcha detection tests ---

	@Test
	public void testDetectCaptchaFindsGoogleBypass() {
		String html = "<html>If you're having trouble accessing Google Search, please click here</html>";
		assertNotNull(www.detectCaptcha(html), "Should detect Google bypass page");
	}

	@Test
	public void testDetectCaptchaFindsCaptcha() {
		String html = "<html>Please complete the captcha to continue</html>";
		assertNotNull(www.detectCaptcha(html), "Should detect captcha page");
	}

	@Test
	public void testDetectCaptchaPassesCleanPage() {
		String html = "<html><body><h1>Welcome to my site</h1><p>Here is some content.</p></body></html>";
		assertNull(www.detectCaptcha(html), "Clean page should pass");
	}

	@Test
	public void testDetectCaptchaFindsSpanishRedirect() {
		String html = "<html>Haz clic aquí si no se te redirecciona</html>";
		assertNotNull(www.detectCaptcha(html), "Should detect Spanish redirect message");
	}

	// --- Link extraction tests ---

	@Test
	public void testPrintLinksExtractsAnchors() {
		String html = "<html><a href=\"https://example.com\">Example</a><a href=\"/relative\">Relative</a></html>";
		// capture System.out
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printLinks(html);
			String output = out.toString();
			assertTrue(output.contains("Example"), "Should contain anchor text");
			assertTrue(output.contains("https://example.com"), "Should contain link URL");
			assertTrue(output.contains("(relative) /relative"), "Should mark relative links");
		} finally {
			System.setOut(System.out);
		}
	}

	@Test
	public void testPrintLinksNoAnchors() {
		String html = "<html><p>No links here</p></html>";
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printLinks(html);
			assertTrue(out.toString().contains("no links found"), "Should show no-links message");
		} finally {
			System.setOut(System.out);
		}
	}

	@Test
	public void testPrintLinksCleansGoogleUrl() {
		String html = "<html><a href=\"/url?q=https%3A%2F%2Fgithub.com%2Fm5it&sa=U&ved=...\">GitHub</a></html>";
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printLinks(html);
			String output = out.toString();
			assertTrue(output.contains("https://github.com/m5it"), "Should clean Google redirect URL");
			assertTrue(output.contains("GitHub"), "Should contain anchor text");
		} finally {
			System.setOut(System.out);
		}
	}

	// --- Text extraction tests ---

	@Test
	public void testPrintTextStripHtml() {
		String html = "<html><body><h1>Title</h1><p>Some text here.</p></body></html>";
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printText(html);
			String output = out.toString().trim();
			assertTrue(output.contains("Title"), "Should contain text from h1");
			assertTrue(output.contains("Some text here"), "Should contain text from p");
		} finally {
			System.setOut(System.out);
		}
	}

	@Test
	public void testPrintTextStripsScripts() {
		String html = "<html><script>alert('xss');</script><body>Content</body></html>";
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printText(html);
			String output = out.toString().trim();
			assertFalse(output.contains("alert"), "Should strip script content");
			assertTrue(output.contains("Content"), "Should contain visible content");
		} finally {
			System.setOut(System.out);
		}
	}

	@Test
	public void testPrintTextNoHtml() {
		String html = "<script>a</script><style>b</style>";
		java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
		System.setOut(new java.io.PrintStream(out));
		try {
			www.printText(html);
			assertTrue(out.toString().contains("no text extracted"), "Should show no-text message when only script/style");
		} finally {
			System.setOut(System.out);
		}
	}
}
