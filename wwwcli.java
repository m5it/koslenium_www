import java.awt.TextArea;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.net.HttpURLConnection;
import java.net.URL;

import javafx.application.Application;
import javafx.scene.Scene;
import javafx.scene.layout.VBox;
import javafx.stage.Stage;

public class UrlSourceViewer extends Application {
    
    private static String targetUrl = null;
    
    public static void main(String[] args) {
        if (args.length > 0) {
            targetUrl = args[0];
        } else {
            System.out.println("Usage: java UrlSourceViewer <URL>");
            System.exit(1);
        }
        
        launch(args);
    }
    
    @Override
    public void start(Stage primaryStage) {
        TextArea textArea = new TextArea();
        textArea.setPrefSize(800, 600);
        textArea.setEditable(false);
        
        VBox root = new VBox(textArea);
        Scene scene = new Scene(root, 800, 600);
        
        primaryStage.setTitle("URL Source Viewer");
        primaryStage.setScene(scene);
        primaryStage.show();
        
        // Fetch and display URL content
        fetchAndDisplayUrlContent(textArea);
    }
    
    private void fetchAndDisplayUrlContent(TextArea textArea) {
        if (targetUrl == null) {
            textArea.setText("No URL provided");
            return;
        }
        
        try {
            URL url = new URL(targetUrl);
            HttpURLConnection connection = (HttpURLConnection) url.openConnection();
            connection.setRequestMethod("GET");
            
            int responseCode = connection.getResponseCode();
            if (responseCode == HttpURLConnection.HTTP_OK) {
                StringBuilder content = new StringBuilder();
                try (BufferedReader reader = new BufferedReader(
                        new InputStreamReader(connection.getInputStream()))) {
                    String line;
                    while ((line = reader.readLine()) != null) {
                        content.append(line).append("\n");
                    }
                }
                textArea.setText(content.toString());
            } else {
                textArea.setText("Error: HTTP " + responseCode);
            }
        } catch (IOException e) {
            textArea.setText("Error fetching URL: " + e.getMessage());
        }
    }
}