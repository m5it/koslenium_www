package com.example.www;

import java.net.CookieManager;
import java.net.CookiePolicy;
import java.net.CookieStore;
import java.net.HttpCookie;
import java.net.URI;
import java.net.URLDecoder;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

import org.json.JSONArray;
import org.json.JSONObject;

	public class www {
	static final String DEFAULT_UA = "Mozilla/5.0 (X11; Linux x86_64; rv:120.0) Gecko/20100101 Firefox/120.0";
	static final int DEFAULT_TIMEOUT = 30;
	static final boolean DEFAULT_FOLLOW_REDIRECTS = true;
	static final boolean DEFAULT_COOKIES = true;
	static final String DEFAULT_COOKIE_FILE = "cookies.json";

	public static void main(String[] args) throws Exception {
		String url = null;
		String configPath = "config.json";
		String uaOverride = null;
		String cookieFile = null;
		Boolean cookiesEnabled = null;
		boolean clearCookies = false;
		boolean linksOnly = false;
		boolean textOnly = false;
		boolean sourceOnly = false;
		String outputFile = null;

		// Parse arguments
		int i = 0;
		while (i < args.length) {
			switch (args[i]) {
				case "--ua":
				case "--user-agent":
					if (i + 1 < args.length) uaOverride = args[++i];
					else { System.err.println("Error: --ua requires a value"); System.exit(1); }
					break;
				case "-c":
				case "--config":
					if (i + 1 < args.length) configPath = args[++i];
					else { System.err.println("Error: --config requires a path"); System.exit(1); }
					break;
				case "--cookies":
					cookiesEnabled = true;
					break;
				case "--no-cookies":
					cookiesEnabled = false;
					break;
				case "--cookie-file":
					if (i + 1 < args.length) cookieFile = args[++i];
					else { System.err.println("Error: --cookie-file requires a path"); System.exit(1); }
					break;
				case "--clear-cookies":
					clearCookies = true;
					break;
				case "--links":
					linksOnly = true;
					break;
				case "--text":
					textOnly = true;
					break;
				case "--source":
					sourceOnly = true;
					break;
				case "-o":
					if (i + 1 < args.length) outputFile = args[++i];
					else { System.err.println("Error: -o requires a file path"); System.exit(1); }
					break;
				case "-h":
				case "--help":
					printUsage();
					return;
				default:
					if (args[i].startsWith("-")) {
						System.err.println("Unknown option: " + args[i]);
						printUsage();
						System.exit(1);
					}
					url = args[i];
					break;
			}
			i++;
		}

		// Resolve cookie file path
		if (cookieFile == null) {
			cookieFile = loadConfigValue(configPath, "cookieFile", DEFAULT_COOKIE_FILE);
		}
		if (cookiesEnabled == null) {
			cookiesEnabled = loadConfigBoolean(configPath, "cookies", DEFAULT_COOKIES);
		}

		// Handle --clear-cookies
		if (clearCookies) {
			Path cf = Paths.get(cookieFile);
			if (Files.exists(cf)) {
				Files.delete(cf);
				System.out.println("Cleared cookie store: " + cookieFile);
			} else {
				System.out.println("Cookie store not found: " + cookieFile);
			}
			if (url == null) return; // no URL, just clean and exit
		}

		// Load basic config
		String userAgent = loadUserAgent(configPath, uaOverride);
		int timeout = loadTimeout(configPath);
		boolean followRedirects = loadFollowRedirects(configPath);

		// Build HttpClient with cookie support
		CookieManager cookieManager = new CookieManager();
		cookieManager.setCookiePolicy(CookiePolicy.ACCEPT_ALL);
		CookieStore cookieStore = cookieManager.getCookieStore();

		HttpClient.Builder clientBuilder = HttpClient.newBuilder()
				.followRedirects(followRedirects ? HttpClient.Redirect.NORMAL : HttpClient.Redirect.NEVER)
				.connectTimeout(Duration.ofSeconds(timeout));

		if (cookiesEnabled) {
			clientBuilder.cookieHandler(cookieManager);
			loadCookies(cookieStore, cookieFile);
		}

		HttpClient client = clientBuilder.build();

		// Build request with browser-like headers
		String targetUrl = (url != null) ? url : "https://www.google.com";
		HttpRequest request = HttpRequest.newBuilder()
				.uri(URI.create(targetUrl))
				.header("User-Agent", userAgent)
				.header("Accept", "text/html,application/xhtml+xml,application/xml;q=0.9,*/*;q=0.8")
				.header("Accept-Language", "en-US,en;q=0.9")
				.header("DNT", "1")
				.timeout(Duration.ofSeconds(timeout))
				.build();

		HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());
		String body = response.body();

		// Captcha / bot-detection check (skip with --source)
		if (!sourceOnly) {
			String captchaMatch = detectCaptcha(body);
			if (captchaMatch != null) {
				System.err.println("Warning: Target returned a bot-detection or captcha page (matched: \"" + captchaMatch + "\")");
				System.err.println("Use --source to view the raw HTML manually.");
				System.exit(1);
			}
		}

		// Output modes
		java.io.ByteArrayOutputStream buf = null;
		java.io.PrintStream origOut = System.out;
		String output;
		if (sourceOnly) {
			output = body;
		} else if (linksOnly) {
			buf = new java.io.ByteArrayOutputStream();
			System.setOut(new java.io.PrintStream(buf));
			printLinks(body);
			System.setOut(origOut);
			output = buf.toString();
		} else if (textOnly) {
			buf = new java.io.ByteArrayOutputStream();
			System.setOut(new java.io.PrintStream(buf));
			printText(body);
			System.setOut(origOut);
			output = buf.toString();
		} else {
			output = body;
		}

		if (outputFile != null) {
			Files.writeString(Paths.get(outputFile), output);
		} else {
			System.out.print(output);
		}

		// Save cookies after request
		if (cookiesEnabled) {
			saveCookies(cookieStore, cookieFile);
		}
	}

	// --- Config loading ---

	static String loadUserAgent(String configPath, String uaOverride) {
		if (uaOverride != null && !uaOverride.isEmpty()) return uaOverride;
		String ua = tryLoadUAFromFile(configPath);
		if (ua != null) return ua;
		Path jarDir = getJarDir();
		if (jarDir != null) {
			ua = tryLoadUAFromFile(jarDir.resolve("config.json").toString());
			if (ua != null) return ua;
		}
		return DEFAULT_UA;
	}

	static String tryLoadUAFromFile(String path) {
		try {
			Path p = Paths.get(path);
			if (Files.exists(p)) {
				JSONObject obj = new JSONObject(new String(Files.readAllBytes(p)));
				if (obj.has("userAgent") && !obj.isNull("userAgent"))
					return obj.getString("userAgent");
			}
		} catch (Exception e) { /* ignore */ }
		return null;
	}

	static String loadConfigValue(String configPath, String key, String defaultValue) {
		try {
			Path p = Paths.get(configPath);
			if (Files.exists(p)) {
				JSONObject obj = new JSONObject(new String(Files.readAllBytes(p)));
				if (obj.has(key) && !obj.isNull(key))
					return obj.getString(key);
			}
		} catch (Exception e) { /* ignore */ }
		return defaultValue;
	}

	static boolean loadConfigBoolean(String configPath, String key, boolean defaultValue) {
		try {
			Path p = Paths.get(configPath);
			if (Files.exists(p)) {
				JSONObject obj = new JSONObject(new String(Files.readAllBytes(p)));
				if (obj.has(key))
					return obj.optBoolean(key, defaultValue);
			}
		} catch (Exception e) { /* ignore */ }
		return defaultValue;
	}

	static int loadTimeout(String configPath) {
		try {
			Path p = Paths.get(configPath);
			if (Files.exists(p)) {
				return new JSONObject(new String(Files.readAllBytes(p)))
					.optInt("timeout", DEFAULT_TIMEOUT);
			}
		} catch (Exception e) { /* ignore */ }
		return DEFAULT_TIMEOUT;
	}

	static boolean loadFollowRedirects(String configPath) {
		try {
			Path p = Paths.get(configPath);
			if (Files.exists(p)) {
				return new JSONObject(new String(Files.readAllBytes(p)))
					.optBoolean("followRedirects", DEFAULT_FOLLOW_REDIRECTS);
			}
		} catch (Exception e) { /* ignore */ }
		return DEFAULT_FOLLOW_REDIRECTS;
	}

	// --- Cookie persistence ---

	static void loadCookies(CookieStore store, String cookieFile) {
		try {
			Path p = Paths.get(cookieFile);
			if (!Files.exists(p)) return;
			String content = new String(Files.readAllBytes(p));
			JSONArray arr = new JSONArray(content);
			for (int i = 0; i < arr.length(); i++) {
				JSONObject obj = arr.getJSONObject(i);
				HttpCookie cookie = new HttpCookie(
					obj.getString("name"),
					obj.optString("value", "")
				);
				if (obj.has("domain")) cookie.setDomain(obj.getString("domain"));
				if (obj.has("path")) cookie.setPath(obj.optString("path", "/"));
				if (obj.has("maxAge")) cookie.setMaxAge(obj.optLong("maxAge", -1));
				cookie.setSecure(obj.optBoolean("secure", false));
				cookie.setHttpOnly(obj.optBoolean("httpOnly", false));
				// Use domain as URI for store
				String domain = cookie.getDomain();
				if (domain != null) {
					URI uri = new URI("https", domain, "/", null);
					store.add(uri, cookie);
				}
			}
		} catch (Exception e) { /* ignore — start fresh */ }
	}

	static void saveCookies(CookieStore store, String cookieFile) {
		try {
			List<HttpCookie> cookies = store.getCookies();
			JSONArray arr = new JSONArray();
			for (HttpCookie cookie : cookies) {
				if (cookie.hasExpired()) continue;
				JSONObject obj = new JSONObject();
				obj.put("name", cookie.getName());
				obj.put("value", cookie.getValue());
				if (cookie.getDomain() != null) obj.put("domain", cookie.getDomain());
				if (cookie.getPath() != null) obj.put("path", cookie.getPath());
				obj.put("maxAge", cookie.getMaxAge());
				obj.put("secure", cookie.getSecure());
				obj.put("httpOnly", cookie.isHttpOnly());
				arr.put(obj);
			}
			Files.writeString(Paths.get(cookieFile), arr.toString(2));
		} catch (Exception e) { /* ignore */ }
	}

	// --- Output formatting ---

	static void printLinks(String html) {
		Pattern pattern = Pattern.compile(
			"<a[^>]*href\\s*=\\s*\"([^\"]+)\"[^>]*>([\\s\\S]*?)</a>",
			Pattern.CASE_INSENSITIVE
		);
		Matcher matcher = pattern.matcher(html);
		int count = 0;
		while (matcher.find()) {
			String rawUrl = matcher.group(1).trim();
			String anchorText = matcher.group(2).replaceAll("<[^>]+>", "").trim();
			if (anchorText.isEmpty()) anchorText = "(no text)";
			// Clean Google redirect URLs (/url?q=...)
			String url = cleanUrl(rawUrl);
			if (!url.isEmpty()) {
				System.out.println("[" + (count++) + "] " + anchorText + " - " + url);
			}
		}
		if (count == 0) {
			System.out.println("(no links found)");
		}
	}

	static String cleanUrl(String raw) {
		if (raw.startsWith("/url?q=")) {
			try {
				String q = raw.substring(7);
				int amp = q.indexOf('&');
				if (amp != -1) q = q.substring(0, amp);
				return URLDecoder.decode(q, "UTF-8");
			} catch (Exception e) {
				return raw;
			}
		}
		if (raw.startsWith("//")) raw = "https:" + raw;
		if (raw.startsWith("/")) raw = "(relative) " + raw;
		return raw;
	}

	static void printText(String html) {
		// Strip all tags, decode common entities
		String text = html
			.replaceAll("<script[^>]*>[\\s\\S]*?</script>", "")
			.replaceAll("<style[^>]*>[\\s\\S]*?</style>", "")
			.replaceAll("<[^>]+>", " ")
			.replaceAll("\\s+", " ")
			.replaceAll("&amp;", "&")
			.replaceAll("&lt;", "<")
			.replaceAll("&gt;", ">")
			.replaceAll("&quot;", "\"")
			.replaceAll("&#\\d+;", " ")
			.trim();
		if (!text.isEmpty()) {
			System.out.println(text);
		} else {
			System.out.println("(no text extracted)");
		}
	}

	static String detectCaptcha(String body) {
		String lower = body.toLowerCase();
		String[][] patterns = {
			{"captcha", "captcha"},
			{"unusual traffic", "unusual traffic"},
			{"please complete the security check", "security check"},
			{"please verify you are a human", "verify human"},
			{"our systems have detected unusual", "detected unusual"},
			{"having trouble accessing", "having trouble accessing"},
			{"haz clic aqu" + '\u00ed' + " si no se te redirecciona", "redirection page"},
			{"before you continue", "before you continue"},
			{"enable javascript", "enable javascript"},
			{"cf-challenge", "cf-challenge"},
			{"attention required", "attention required"},
			{"please click here", "please click here"},
		};
		for (String[] pair : patterns) {
			if (lower.contains(pair[0])) {
				return pair[1];
			}
		}
		return null;
	}

	static Path getJarDir() {
		try {
			Path jarPath = Paths.get(
				www.class.getProtectionDomain().getCodeSource().getLocation().toURI()
			);
			return jarPath.getParent();
		} catch (Exception e) { return null; }
	}

	static void printUsage() {
		System.out.println("Usage: java -jar wwwcli.jar [options] [url]");
		System.out.println();
		System.out.println("Options:");
		System.out.println("  --ua, --user-agent <string>  Set custom User-Agent header");
		System.out.println("  -c, --config <path>          Path to config.json (default: ./config.json)");
		System.out.println("  --cookies                    Enable cookie persistence");
		System.out.println("  --no-cookies                 Disable cookie persistence");
		System.out.println("  --cookie-file <path>         Cookie store file (default: ./cookies.json)");
		System.out.println("  --clear-cookies              Clear cookie store (if URL given, fetches after clear)");
		System.out.println("  --links                      Extract all links from HTML");
		System.out.println("  --text                       Strip HTML tags and show readable text");
		System.out.println("  --source                     Show raw HTML (bypasses captcha check)");
		System.out.println("  -o <file>                    Save output to file (instead of stdout)");
		System.out.println("  -h, --help                   Show this help");
		System.out.println();
		System.out.println("Config file (config.json):");
		System.out.println("  {");
		System.out.println("    \"userAgent\": \"...\",");
		System.out.println("    \"cookies\": true,");
		System.out.println("    \"cookieFile\": \"cookies.json\",");
		System.out.println("    \"timeout\": 30,");
		System.out.println("    \"followRedirects\": true");
		System.out.println("  }");
		System.out.println();
		System.out.println("Precedence: CLI args > config.json > built-in defaults");
	}
}
