package com.example.genai.exception;

public class AiProviderUnavailableException extends RuntimeException {

    public AiProviderUnavailableException(String message, Throwable cause) {
        super(message, cause);
    }
}
