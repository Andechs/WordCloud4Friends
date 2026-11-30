package app.wordcloud4friends;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class WordCloudApplication {

    public static void main(String[] args) {
        SpringApplication.run(WordCloudApplication.class, args);
    }
}
