package com.herbillon.guitar.network;

import android.content.Context;
import android.util.Log;
import android.util.LruCache;

import com.android.volley.DefaultRetryPolicy;
import com.android.volley.NoConnectionError;
import com.android.volley.TimeoutError;
import com.android.volley.VolleyError;
import com.herbillon.guitar.BuildConfig;
import com.android.volley.Request;
import com.android.volley.RequestQueue;
import com.android.volley.toolbox.JsonArrayRequest;
import com.android.volley.toolbox.JsonObjectRequest;
import com.android.volley.toolbox.StringRequest;
import com.android.volley.toolbox.Volley;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

import androidx.lifecycle.MutableLiveData;
import androidx.lifecycle.Observer;

public class GuitarAPI {
    public static final String API_BASE_URL = BuildConfig.API_BASE_URL;

    public static JSONArray dataChords = null;
    public static JSONArray dataScales = null;
    public static JSONArray dataSongs = null;
    public static JSONObject dataSongLastPlayed = null;

    // For Music
    private final Map<Integer, JSONObject> musicCache = new HashMap<>();
    private final Map<Integer, JSONArray> musicChordsCache = new HashMap<>();

    public JSONObject getMusic(int id) {
        return musicCache.get(id);
    }

    public JSONArray getMusicChords(int id) {
        return musicChordsCache.get(id);
    }

    public boolean isMusicCached(int id) {
        return musicCache.containsKey(id) && musicChordsCache.containsKey(id);
    }

    public void invalidateMusic(int id) {
        musicCache.remove(id);
        musicChordsCache.remove(id);
    }

    // For tablature
    private static final int TABLATURE_CACHE_SIZE = 3;
    private final LruCache<Integer, JSONObject> tablatureCache = new LruCache<>(TABLATURE_CACHE_SIZE);

    public JSONObject getTablature(int id) {
        return tablatureCache.get(id);
    }

    public boolean isTablatureCached(int id) {
        return tablatureCache.get(id) != null;
    }

    public void invalidateTablature(int id) {
        tablatureCache.remove(id);
    }

    // For Musics
    private String cachedSort;
    private boolean cachedFavorite;
    private boolean cachedRiff;
    private String cachedStatus;
    private String cachedDifficulty;
    private boolean musicsStale = true;

    private static RequestQueue requestQueue;

    public enum Resource { CHORDS, SCALES, MUSICS, MUSIC, TABLATURE }
    private final Map<Resource, MutableLiveData<GuitarAPI>> liveDatas = new EnumMap<>(Resource.class);

    public GuitarAPI() {
        for (Resource resource : Resource.values()) {
            liveDatas.put(resource, new MutableLiveData<>());
        }
    }

    public void addObserver(Resource resource, Observer<? super GuitarAPI> observer) {
        liveDatas.get(resource).observeForever(observer);
    }

    public void removeObserver(Resource resource, Observer<? super GuitarAPI> observer) {
        liveDatas.get(resource).removeObserver(observer);
    }

    private void notifyObservers(Resource resource) {
        liveDatas.get(resource).setValue(this);
    }

    public void start(Context context) {
        requestQueue = Volley.newRequestQueue(context);
    }

    private <T> void enqueue(Request<T> request) {
        request.setRetryPolicy(new DefaultRetryPolicy(30000, 1, 1f));
        requestQueue.add(request);
    }

    /**
     * Ping Render every 13 minutes to prevent it from going into sleep mode
     */
    public void pingApi() {
        String url = API_BASE_URL + "/ping";
        Log.d("GuitarAPI", "pinging api to keep server awake");

        StringRequest request = new StringRequest(Request.Method.GET, url,
                response -> Log.d("GuitarAPI", "ping ok"),
                error -> Log.e("GuitarAPI", "ping failed: " + error.toString())
        );
        enqueue(request);
    }

    /**
     * Fetches all chords
     */
    public void fetchChords() {
        String url = API_BASE_URL + "/chords";

        Log.d("GuitarAPI", "fetching chords");
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas received : " + response);
                    dataChords = response;
                    notifyObservers(Resource.CHORDS);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    /**
     * Fetches all scales
     */
    public void fetchScales() {
        String url = API_BASE_URL + "/scales";

        Log.d("GuitarAPI", "fetching scales");
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas received : " + response);
                    dataScales = response;
                    notifyObservers(Resource.SCALES);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    public boolean isMusicsCacheValid(String sort, boolean favorite, boolean riff,
                                      String status, String difficulty) {
        return dataSongs != null
                && !musicsStale
                && Objects.equals(sort, cachedSort)
                && favorite == cachedFavorite
                && riff == cachedRiff
                && Objects.equals(status, cachedStatus)
                && Objects.equals(difficulty, cachedDifficulty);
    }

    /**
     * Fetches all music that match the selected filter
     *
     * @param sort,       sort of the musics
     * @param favorite,   boolean favorite or not
     * @param riff,       boolean riff or not
     * @param status,     to learn, learnt, learned
     * @param difficulty, easy, medium, hard
     */
    public void fetchMusics(String sort, boolean favorite, boolean riff, String status, String difficulty) {
        String url = API_BASE_URL + "/get/musics/" + sort;

        List<String> params = new ArrayList<>();

        if (favorite) {
            params.add("favorite=true");
        }
        if (riff) {
            params.add("riff=true");
        }
        if (status != null) {
            params.add("status=" + status);
        }
        if (difficulty != null) {
            params.add("difficulty=" + difficulty);
        }
        if (!params.isEmpty()) {
            url += "?" + String.join("&", params);
        }

        Log.d("GuitarAPI", "fetching musics");
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas received : " + response);
                    dataSongs = response;
                    cachedSort = sort;
                    cachedFavorite = favorite;
                    cachedRiff = riff;
                    cachedStatus = status;
                    cachedDifficulty = difficulty;
                    musicsStale = false;
                    notifyObservers(Resource.MUSICS);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    public void prefetchTablature(int musicId) {
        if (!isTablatureCached(musicId)) {
            fetchTablature(musicId);
        }
    }

    /**
     * Fetches the data for last music played
     */
    public void fetchMusicLastPlayed() {
        String url = API_BASE_URL + "/get/music/last-played";
        Log.d("GuitarAPI", "fetching music");
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas music last play : " + response);
                    dataSongLastPlayed = response;
                    notifyObservers(Resource.MUSICS);

                    int lastId = response.optInt("id", -1);
                    if (lastId != -1) {
                        prefetchTablature(lastId);
                    }
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    /**
     * Fetches the data for the selected music
     *
     * @param id, id of the music
     */
    public void fetchMusic(int id) {
        String url = API_BASE_URL + "/get/music/" + id;
        Log.d("GuitarAPI", "fetching music");
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas music : " + response);
                    musicCache.put(id, response);
                    notifyObservers(Resource.MUSIC);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    /**
     * Fetches the chords data for the selected music
     *
     * @param id, id of the music
     */
    public void fetchMusicChords(int id) {
        String url = API_BASE_URL + "/get/music/" + id + "/chords";
        Log.d("GuitarAPI", "fetching music");
        JsonArrayRequest request = new JsonArrayRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "datas music : " + response);
                    musicChordsCache.put(id, response);
                    notifyObservers(Resource.MUSIC);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    /**
     * Fetches the tablature data for the selected music
     *
     * @param id, id of the music
     */
    public void fetchTablature(int id) {
        String url = API_BASE_URL + "/get/music/" + id + "/tablature";
        Log.d("GuitarAPI", "fetching tablature");
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.GET,
                url, null,
                response -> {
                    Log.d("GuitarAPI", "tablature received : " + response);
                    tablatureCache.put(id, response);
                    notifyObservers(Resource.TABLATURE);
                }, error -> {

            handleError(error);
        }
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        request.setRetryPolicy(new DefaultRetryPolicy(30000, 0, 1f));
        enqueue(request);
    }

    /**
     * Function to add a music to these favorites
     *
     * @param sort,       the sort
     * @param id,         id of the music
     * @param favorite,   a boolean true or false
     * @param inFavorite, a boolean value of its previous value
     * @param inRiff,     boolean value for the riff
     * @param status,     the status selected
     * @param difficulty, the difficulty selected
     */
    public void patchMusicFavorite(String sort, int id, boolean favorite, boolean inFavorite, boolean inRiff, String status, String difficulty) {
        String url = API_BASE_URL + "/patch/music/" + id + "/favorite";

        JSONObject body = new JSONObject();
        try {
            body.put("favorite", !favorite);
        } catch (JSONException e) {
            e.printStackTrace();
        }

        Log.d("GuitarAPI", "patching music favorite " + url);
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.PATCH,
                url, body,
                response -> {
                    Log.d("GuitarAPI", "datas received : " + response);
                    invalidateMusic(id);
                    fetchMusics(sort, inFavorite, inRiff, status, difficulty);
                    notifyObservers(Resource.MUSICS);
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/merge-patch+json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }

    /**
     * Function to patch the music
     * For comment, difficulty and status of the music
     *
     * @param id,    id of the music
     * @param field, field (comment, difficulty or progress)
     * @param value, new value
     */
    public void patchMusic(int id, String field, Object value) {
        String url = API_BASE_URL + "/patch/music/" + id + "/" + field;

        JSONObject body = new JSONObject();
        try {
            body.put(field, value);
        } catch (JSONException e) {
            e.printStackTrace();
        }

        Log.d("GuitarAPI", "patching music " + url);
        JsonObjectRequest request = new JsonObjectRequest(Request.Method.PATCH,
                url, body,
                response -> {
                    Log.d("GuitarAPI", "datas received : " + response);
                    fetchMusic(id);
                    musicsStale = true;
                    fetchMusicLastPlayed();
                }, this::handleError
        ) {
            @Override
            public Map<String, String> getHeaders() {
                Map<String, String> headers = new HashMap<>();
                headers.put("Content-Type", "application/merge-patch+json");
                headers.put("Accept", "application/json");
                return headers;
            }
        };
        enqueue(request);
    }


    // ------- ERRORS ------- //
    public interface ErrorListener {
        void onError(String message);
    }

    private ErrorListener errorListener;

    public void setErrorListener(ErrorListener listener) {
        errorListener = listener;
    }

    private void handleError(VolleyError error) {
        if (error.networkResponse != null) {
            Log.e("GuitarAPI", "Status: " + error.networkResponse.statusCode);
            if (error.networkResponse.data != null) {
                Log.e("GuitarAPI", "Body: " + new String(error.networkResponse.data));
            }
        } else {
            Log.e("GuitarAPI", error.toString());
        }
        if (errorListener != null) {
            errorListener.onError(getErrorMessage(error));
        }
    }

    private String getErrorMessage(VolleyError error) {
        if (error instanceof NoConnectionError) return "Pas de connexion au serveur";
        if (error instanceof TimeoutError) return "Le serveur met trop de temps à répondre";
        if (error.networkResponse != null) return "Erreur serveur (" + error.networkResponse.statusCode + ")";
        return "Une erreur est survenue";
    }
}