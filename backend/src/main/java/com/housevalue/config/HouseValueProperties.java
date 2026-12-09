package com.housevalue.config;

import lombok.Getter;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Getter
@Setter
@Component
@ConfigurationProperties(prefix = "housevalue")
public class HouseValueProperties {

    private PublicApi publicApi = new PublicApi();
    private Kakao kakao = new Kakao();
    private Auth auth = new Auth();
    private Gemini gemini = new Gemini();
    private Vworld vworld = new Vworld();
    private Naver naver = new Naver();

    @Getter
    @Setter
    public static class PublicApi {
        private String serviceKey = "";
        private Endpoints endpoints = new Endpoints();
    }

    @Getter
    @Setter
    public static class Endpoints {
        private String aptTrade;
        private String aptRent;
        private String aptSilv;
        private String aptList;
        private String aptBasis;
        private String aptDetail;
        private String buildingRecap;
        private String buildingTitle;
    }

    @Getter
    @Setter
    public static class Kakao {
        private String restApiKey = "";
        private String clientSecret = "";
    }

    @Getter
    @Setter
    public static class Auth {
        private String jwtSecret = "zippin-default-jwt-secret-change-in-production-2026";
    }

    @Getter
    @Setter
    public static class Gemini {
        private String apiKey = "";
        private String model = "gemini-3.5-flash-lite";
    }

    @Getter
    @Setter
    public static class Vworld {
        private String apiKey = "";
        private String domain = "https://housevalue.vercel.app";
    }

    @Getter
    @Setter
    public static class Naver {
        private String apiKeyId = "";
        private String apiKey = "";
    }
}
