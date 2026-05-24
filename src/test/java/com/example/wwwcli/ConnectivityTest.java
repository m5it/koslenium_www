package com.example.wwwcli;

import org.junit.jupiter.api.Test;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import static org.junit.jupiter.api.Assertions.assertEquals;

public class ConnectivityTest {

    @Test
    public void testGoogleConnectivity() throws Exception {
        HttpClient client = HttpClient.newHttpClient();
        HttpRequest request = HttpRequest.newBuilder()
                .uri(URI.create("https://www.google.com"))
                .build();

        HttpResponse<String> response = client.send(request, HttpResponse.BodyHandlers.ofString());

        // Check if status code is 200 OK
        assertEquals(200, response.statusCode(), "Google should return HTTP 200");
        
        // Verify we actually got some content (checking for presence of a common tag or just non-empty)
        String body = response.body();
        assert(body != null && !body.isEmpty());
        assert(body.contains("<html"));
    }
}