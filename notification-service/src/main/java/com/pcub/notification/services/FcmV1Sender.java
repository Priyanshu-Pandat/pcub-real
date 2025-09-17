//package com.pcub.notification.services;
//
//import com.google.auth.oauth2.GoogleCredentials;
//import org.springframework.core.io.ClassPathResource;
//import org.springframework.http.*;
//import org.springframework.web.client.RestTemplate;
//
//import java.io.InputStream;
//import java.util.List;
//
//public class FcmV1Sender {
//
//    public static void main(String[] args) throws Exception {
//        // ✅ Step 1: Load serviceAccountKey.json from resources
//        ClassPathResource resource = new ClassPathResource("pcub-1720-firebase-adminsdk-fbsvc-80a83c90f3.json");
//        InputStream serviceAccountStream = resource.getInputStream();
//
//        GoogleCredentials googleCredentials = GoogleCredentials
//                .fromStream(serviceAccountStream)
//                .createScoped(List.of("https://www.googleapis.com/auth/firebase.messaging"));
//
//        googleCredentials.refreshIfExpired();
//        String accessToken = googleCredentials.getAccessToken().getTokenValue();
//
//        System.out.println("✅ Access Token: " + accessToken);
//
//        // ✅ Step 2: FCM payload
//        String deviceToken = "efHYZ6IxR4WcLvAlIq_4HZ:APA91bHmnVrwMwnpTu-xxDBiu54_8SZBHRDjcnPhhW-dLQQGYREpSVop_n6Q1BrMEJTXSqeRBlZ4xw4XZXQr6qJWdx40uGPnx9JMPjsJP-a27xMLFCYGpp0s"; // React Native app ka token yaha dal
//
//        String payload = "{\n" +
//                "  \"message\": {\n" +
//                "    \"token\": \"" + deviceToken + "\",\n" +
//                "    \"notification\": {\n" +
//                "      \"title\": \"🚀 Hello from Java!\",\n" +
//                "      \"body\": \"This is your first HTTP v1 push from backend\"\n" +
//                "    },\n" +
//                "    \"android\": {\n" +
//                "      \"notification\": {\n" +
//                "        \"channel_id\": \"default\"\n" +
//                "      }\n" +
//                "    }\n" +
//                "  }\n" +
//                "}";
//
//        System.out.println("📦 Payload: " + payload);
//
//        // ✅ Step 3: HTTP request
//        String projectId = "testing-9649"; // apna Firebase project ID
//        String fcmUrl = "https://fcm.googleapis.com/v1/projects/" + projectId + "/messages:send";
//
//        HttpHeaders headers = new HttpHeaders();
//        headers.setBearerAuth(accessToken);
//        headers.setContentType(MediaType.APPLICATION_JSON);
//
//        HttpEntity<String> request = new HttpEntity<>(payload, headers);
//
//        RestTemplate restTemplate = new RestTemplate();
//        ResponseEntity<String> response = restTemplate.exchange(
//                fcmUrl,
//                HttpMethod.POST,
//                request,
//                String.class
//        );
//
//        System.out.println("🔔 Response: " + response.getStatusCode());
//        System.out.println("📬 Body: " + response.getBody());
//    }
//}
//
