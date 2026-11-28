package io.github.anshulsonone.winnow;

import io.github.anshulsonone.winnow.core.FingerprintIndex;
import io.github.anshulsonone.winnow.core.PlagiarismDetector;
import io.github.anshulsonone.winnow.demo.SeedData;
import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.context.annotation.Bean;

@SpringBootApplication
public class WinnowApplication {

    public static void main(String[] args) {
        SpringApplication.run(WinnowApplication.class, args);
    }

    @Bean
    FingerprintIndex fingerprintIndex() {
        FingerprintIndex index = new FingerprintIndex();
        SeedData.corpus().forEach(index::add);
        return index;
    }

    @Bean
    PlagiarismDetector plagiarismDetector(FingerprintIndex index) {
        return new PlagiarismDetector(index);
    }
}
