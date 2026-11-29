package com.skillbridge.backend.api.ai;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

/**
 * THE SETTINGS OF THE ASSISTANT — every key of the provider contract, in one
 * bound object.
 *
 * <p><strong>WHERE THE KEYS COME FROM</strong><br>
 * The pattern is the project's own: {@code skillbridge.<area>.<key>} reads from
 * {@code SKILLBRIDGE_<AREA>_<KEY>} in the environment. The key, the base url
 * and the model are therefore set by the environment of the deployment and by
 * nothing else — never in {@code application.yml}, never in a source file,
 * never in the pack and never in the browser.
 *
 * <p><strong>THE DEFAULTS ARE THE CONTRACT'S DEFAULTS</strong><br>
 * Every default below is the one written down in the provider contract, so a
 * deployment that configures nothing behaves exactly as the contract says: the
 * assistant is off, the quota is twenty calls an hour, a question is at most
 * two thousand characters, a provider response is at most 256 KiB and an
 * answer is at most eight thousand characters.
 *
 * <p><strong>THE PROVIDER IS NOT ONE OF THE DEFAULTS</strong><br>
 * The provider is empty here, and empty means "not chosen". There is no
 * default provider in this project: a deployment that starts without choosing
 * one refuses to start with a sentence that names the setting (see
 * {@link AiProviderGuard}). The mock is a sandbox tool and is never a default.
 *
 * <p><strong>THE API KEY IS A PROPERTY AND NOT A CONSTANT</strong><br>
 * It is bound like every other setting and it is empty by default. Nothing in
 * this project reads it except the provider adapter, which puts it in an
 * {@code Authorization} header and never anywhere else.
 */
@Component
@ConfigurationProperties(prefix = "skillbridge.ai")
public class AiProviderProperties {

    /** Whether the assistant is available in this deployment. Off by default. */
    private boolean enabled = false;

    /** Which provider is used: {@code mock} or {@code real}. Empty means "not chosen". */
    private String provider = "";

    /** The model identifier the provider uses. Empty means "none configured". */
    private String model = "";

    /** The base url of the provider. */
    private String baseUrl = "";

    private String serviceUrl = "";

    private int serviceTimeoutMs = 35000;

    /** The api key of the provider. The environment only; never written down. */
    private String apiKey = "";

    /** How long the adapter waits for the connection, in milliseconds. */
    private int connectTimeoutMs = 5000;

    /** How long the adapter waits for the answer, in milliseconds. */
    private int readTimeoutMs = 20000;

    /** A provider response larger than this is refused and never read into memory. */
    private int maxResponseBytes = 262144;

    /** The answer is cut to this many characters. */
    private int maxAnswerChars = 8000;

    /** How many calls one caller may make in one hour. */
    private int quotaPerHour = 20;

    /** The longest question the assistant accepts, measured after trimming. */
    private int maxQuestionLength = 2000;

    /** How many context rows are sent to the provider at most. */
    private int maxContextMessages = 12;

    /** How many characters the assembled context may have at most. */
    private int maxContextChars = 4000;

    /** Whether the assistant is available in this deployment. */
    public boolean isEnabled() {
        return enabled;
    }

    /** Sets whether the assistant is available in this deployment. */
    public void setEnabled(boolean enabled) {
        this.enabled = enabled;
    }

    /** Which provider is used. */
    public String getProvider() {
        return provider;
    }

    /** Sets which provider is used. */
    public void setProvider(String provider) {
        this.provider = provider;
    }

    /** The model identifier the provider uses. */
    public String getModel() {
        return model;
    }

    /** Sets the model identifier the provider uses. */
    public void setModel(String model) {
        this.model = model;
    }

    /** The base url of the provider. */
    public String getBaseUrl() {
        return baseUrl;
    }

    /** Sets the base url of the provider. */
    public void setBaseUrl(String baseUrl) {
        this.baseUrl = baseUrl;
    }

    /** The api key of the provider. */
    public String getApiKey() {
        return apiKey;
    }

    /** Sets the api key of the provider. */
    public void setApiKey(String apiKey) {
        this.apiKey = apiKey;
    }

    /** How long the adapter waits for the connection, in milliseconds. */
    public int getConnectTimeoutMs() {
        return connectTimeoutMs;
    }

    /** Sets how long the adapter waits for the connection, in milliseconds. */
    public void setConnectTimeoutMs(int connectTimeoutMs) {
        this.connectTimeoutMs = connectTimeoutMs;
    }

    /** How long the adapter waits for the answer, in milliseconds. */
    public int getReadTimeoutMs() {
        return readTimeoutMs;
    }

    /** Sets how long the adapter waits for the answer, in milliseconds. */
    public void setReadTimeoutMs(int readTimeoutMs) {
        this.readTimeoutMs = readTimeoutMs;
    }

    /** A provider response larger than this is refused and never read into memory. */
    public int getMaxResponseBytes() {
        return maxResponseBytes;
    }

    /** Sets the size a provider response may not exceed. */
    public void setMaxResponseBytes(int maxResponseBytes) {
        this.maxResponseBytes = maxResponseBytes;
    }

    /** The answer is cut to this many characters. */
    public int getMaxAnswerChars() {
        return maxAnswerChars;
    }

    /** Sets how many characters an answer may have. */
    public void setMaxAnswerChars(int maxAnswerChars) {
        this.maxAnswerChars = maxAnswerChars;
    }

    /** How many calls one caller may make in one hour. */
    public int getQuotaPerHour() {
        return quotaPerHour;
    }

    /** Sets how many calls one caller may make in one hour. */
    public void setQuotaPerHour(int quotaPerHour) {
        this.quotaPerHour = quotaPerHour;
    }

    /** The longest question the assistant accepts, measured after trimming. */
    public int getMaxQuestionLength() {
        return maxQuestionLength;
    }

    /** Sets the longest question the assistant accepts. */
    public void setMaxQuestionLength(int maxQuestionLength) {
        this.maxQuestionLength = maxQuestionLength;
    }

    /** How many context rows are sent to the provider at most. */
    public int getMaxContextMessages() {
        return maxContextMessages;
    }

    /** Sets how many context rows are sent to the provider at most. */
    public void setMaxContextMessages(int maxContextMessages) {
        this.maxContextMessages = maxContextMessages;
    }

    /** How many characters the assembled context may have at most. */
    public int getMaxContextChars() {
        return maxContextChars;
    }

    /** Sets how many characters the assembled context may have at most. */
    public void setMaxContextChars(int maxContextChars) {
        this.maxContextChars = maxContextChars;
    }

    public String getServiceUrl() {
        return serviceUrl;
    }

    public void setServiceUrl(String serviceUrl) {
        this.serviceUrl = serviceUrl;
    }

    public int getServiceTimeoutMs() {
        return serviceTimeoutMs;
    }

    public void setServiceTimeoutMs(int serviceTimeoutMs) {
        this.serviceTimeoutMs = serviceTimeoutMs;
    }
}
