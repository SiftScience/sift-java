package com.siftscience;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import okhttp3.HttpUrl;
import okhttp3.OkHttpClient;
import okhttp3.Response;

/**
 * EventRequest is the request type for the Sift Events API.
 * <a href="https://siftscience.com/developers/docs/curl/events-api">Events API</a>
 */
public class EventRequest extends SiftRequest<EventResponse> {
    // The abuse types to return synchronous scores for.
    private List<String> abuseTypes;
    // The signal aliases to return; cleaned (trimmed, deduplicated) by withSignals.
    private List<String> returnSignals;
    private boolean isWorkflowStatus = false;
    private boolean forceWorkflowRun = false;
    private boolean isReturnRouteInfo = false;
    private boolean returnScorePercentiles = false;
    private boolean returnWarnings = false;

    EventRequest(HttpUrl baseUrl, String accountId, HttpClient client, FieldSet fields) {
        super(baseUrl, accountId, client, fields);
        abuseTypes = null;
    }

    @Override
    EventResponse buildResponse(Response response, FieldSet requestFields)
        throws IOException {
        return new EventResponse(response, requestFields);
    }

    @Override
    protected HttpUrl path(HttpUrl baseUrl) {
        HttpUrl.Builder builder = baseUrl.newBuilder()
            .addPathSegment("v205").addPathSegment("events");

        if (isWorkflowStatus) {
            builder.addQueryParameter("return_workflow_status", "true");
        } else if (abuseTypes != null) {
            builder.addQueryParameter("return_score", "true");
        }
        if (isReturnRouteInfo) {
            builder.addQueryParameter("return_route_info", "true");
        }
        if (forceWorkflowRun) {
            builder.addQueryParameter("force_workflow_run", "true");
        }

        List<String> fields = new ArrayList<>();
        if (returnScorePercentiles) {
            fields.add("score_percentiles");
        }
        if (returnWarnings) {
            fields.add("warnings");
        }
        if (!fields.isEmpty()) {
            builder.addQueryParameter("fields", StringUtils.joinWithComma(fields));
        }

        // returnScore and abuseTypes are encoded into the URL as query params rather than JSON.
        if (abuseTypes != null && !abuseTypes.isEmpty()) {
            builder.addQueryParameter("abuse_types", StringUtils.joinWithComma(abuseTypes));
        }
        if (returnSignals != null && !returnSignals.isEmpty()) {
            builder.addQueryParameter("return_signals", StringUtils.joinWithComma(returnSignals));
        }
        return builder.build();
    }

    public EventRequest withScores(String... abuseTypes) {
        this.abuseTypes = Arrays.asList(abuseTypes);
        return this;
    }

    /**
     * Requests the given signal aliases in the response ({@code return_signals}).
     * Returned in {@code ScoreResponse#getSignals()} and {@code ScoreResponse#getSignalErrors()}.
     *
     * <p>Signals are only returned on a synchronous response, so this must be combined with
     * {@link #withScores(String...)} or {@link #withWorkflowStatus()}; it does not enable either.
     * Null, blank and duplicate aliases are dropped and aliases are trimmed. The server limits
     * a request to 15 aliases; no limit or alias validation is applied here.
     */
    public EventRequest withSignals(String... signals) {
        Set<String> cleaned = new LinkedHashSet<>();
        if (signals != null) {
            for (String signal : signals) {
                if (signal != null && !signal.trim().isEmpty()) {
                    cleaned.add(signal.trim());
                }
            }
        }
        this.returnSignals = new ArrayList<>(cleaned);
        return this;
    }

    public EventRequest withWorkflowStatus() {
        this.isWorkflowStatus = true;
        return this;
    }

    public EventRequest withForceWorkflowRun() {
        this.forceWorkflowRun = true;
        return this;
    }

    public EventRequest withRouteInfo() {
        this.isReturnRouteInfo = true;
        return this;
    }

    public EventRequest withScorePercentiles() {
        this.returnScorePercentiles = true;
        return this;
    }

    public EventRequest withWarnings() {
        this.returnWarnings = true;
        return this;
    }
}
