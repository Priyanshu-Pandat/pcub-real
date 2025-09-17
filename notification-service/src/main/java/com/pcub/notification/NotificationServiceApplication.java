package com.pcub.notification;

import com.google.auth.oauth2.GoogleCredentials;
import com.google.firebase.FirebaseApp;
import com.google.firebase.FirebaseOptions;
import com.google.firebase.messaging.FirebaseMessaging;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;
import org.springframework.core.io.ClassPathResource;

import java.io.IOException;

@SpringBootApplication
public class NotificationServiceApplication {

	@Bean
	FirebaseMessaging firebaseMessaging() throws IOException{
		GoogleCredentials googleCredentials = GoogleCredentials
				.fromStream(new ClassPathResource("pcub-1720-firebase-adminsdk-fbsvc-80a83c90f3.json").getInputStream());
		FirebaseOptions firebaseOptions = FirebaseOptions.builder()
				.setCredentials(googleCredentials).build();
		FirebaseApp app = FirebaseApp.initializeApp(firebaseOptions,"PCub-1720");
		return FirebaseMessaging.getInstance(app);
	}
	public static void main(String[] args) {

		SpringApplication.run(NotificationServiceApplication.class, args);
	}

}
