package com.herbillon.guitar.ui.musics;

import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.view.LayoutInflater;
import android.view.View;
import android.view.ViewGroup;
import android.widget.SeekBar;

import androidx.annotation.NonNull;
import androidx.fragment.app.Fragment;
import androidx.lifecycle.Observer;
import androidx.navigation.Navigation;

import com.google.android.material.chip.Chip;
import com.google.android.material.chip.ChipGroup;
import com.herbillon.guitar.GuitarApp;
import com.herbillon.guitar.MainActivity;
import com.herbillon.guitar.R;
import com.herbillon.guitar.Refreshable;
import com.herbillon.guitar.databinding.FragmentMusicBinding;
import com.herbillon.guitar.model.Chord;
import com.herbillon.guitar.model.Music;
import com.herbillon.guitar.network.GuitarAPI;
import com.herbillon.guitar.ui.chords.ChordParser;
import com.herbillon.guitar.ui.chords.ChordZoomDialog;
import com.herbillon.guitar.ui.player.YoutubePlayerController;
import com.herbillon.guitar.utils.MusicConstants;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.util.Locale;

public class MusicFragment extends Fragment implements Observer, Refreshable {

    private FragmentMusicBinding binding;
    private GuitarAPI guitarAPI;
    private Music music;
    private int musicId;
    private String[] musicChords = new String[0];

    // YouTube player
    private YoutubePlayerController player;
    private String videoId;
    private String loadedVideoId;
    private double videoStartSeconds;
    private boolean isListening;
    private boolean hasStarted;
    private final Handler timerHandler = new Handler(Looper.getMainLooper());
    private int elapsedSeconds;

    @Override
    public View onCreateView(@NonNull LayoutInflater inflater,
                             ViewGroup container, Bundle savedInstanceState) {
        binding = FragmentMusicBinding.inflate(inflater, container, false);
        binding.scrollContent.setVisibility(View.GONE);
        ((MainActivity) requireActivity()).showLoading();

        guitarAPI = ((GuitarApp) requireActivity().getApplication()).guitarAPI;
        musicId = requireArguments().getInt("musicId");

        player = new YoutubePlayerController(binding.youtubeWebView);
        loadedVideoId = null;
        isListening = false;
        hasStarted = false;
        elapsedSeconds = 0;

        binding.btnListen.setOnClickListener(v -> toggleListening());
        binding.btnRestart.setOnClickListener(v -> restart());
        binding.btnTablature.setOnClickListener(this::openTablature);

        if (!guitarAPI.isMusicCached(musicId)) {
            guitarAPI.fetchMusic(musicId);
            guitarAPI.fetchMusicChords(musicId);
        }
        if (GuitarAPI.dataChords == null) {
            guitarAPI.fetchChords();
        }
        guitarAPI.addObserver(GuitarAPI.Resource.MUSIC, this);

        return binding.getRoot();
    }

    private void openTablature(View view) {
        if (music == null) return;
        Bundle args = new Bundle();
        args.putInt("musicId", musicId);
        args.putString("musicTitle", music.getTitle());
        args.putString("musicArtist", music.getArtist());
        Navigation.findNavController(view).navigate(R.id.actionMusicFragToTablatureFrag, args);
    }

    private void processDatas() {
        JSONObject data = guitarAPI.getMusic(musicId);
        if (data == null) return;

        try {
            music = new Music(
                    musicId,
                    data.getString("title"),
                    data.getString("artist"),
                    data.getBoolean("favorite"),
                    data.getString("difficulty"),
                    data.getInt("progress"),
                    data.getInt("tempo"),
                    data.getString("time_signature"),
                    data.optString("comment", null),
                    data.getBoolean("riff")
            );

            JSONArray chords = guitarAPI.getMusicChords(musicId);
            musicChords = new String[chords == null ? 0 : chords.length()];
            for (int i = 0; i < musicChords.length; i++) {
                musicChords[i] = chords.getString(i);
            }
        } catch (JSONException e) {
            e.printStackTrace();
        }

        JSONObject video = data.optJSONObject("video");
        videoId = video == null ? null : video.optString("videoId", null);
        videoStartSeconds = video == null ? 0 : video.optDouble("startSec", 0);
    }

    private void refreshUI() {
        ((MainActivity) requireActivity()).hideLoading();
        binding.scrollContent.setVisibility(View.VISIBLE);

        binding.textBpm.setText(music.getTempo() + " BPM · " + music.getTimeSignature());
        binding.iconFavorite.setVisibility(visibleIf(music.getFavorite()));
        binding.textFavorite.setVisibility(visibleIf(music.getFavorite()));
        binding.iconRiff.setVisibility(visibleIf(music.getRiff()));
        binding.textRiff.setVisibility(visibleIf(music.getRiff()));

        setupComment();
        setupChords();
        setupProgress();
        setupDifficultyChips();
        setupPlayer();
    }

    private int visibleIf(boolean condition) {
        return condition ? View.VISIBLE : View.INVISIBLE;
    }

    private void setupComment() {
        binding.textComment.setText(music.getComment() == null ? "" : music.getComment());
        binding.textComment.setOnFocusChangeListener((v, hasFocus) -> {
            if (hasFocus) return;
            String newComment = binding.textComment.getText().toString().trim();
            if (!newComment.equals(music.getComment())) {
                guitarAPI.patchMusic(musicId, "comment", newComment);
            }
        });
    }

    private void setupChords() {
        int visibility = musicChords.length == 0 ? View.GONE : View.VISIBLE;
        binding.titleChords.setVisibility(visibility);
        binding.chipGroupChords.setVisibility(visibility);
        binding.chipGroupChords.removeAllViews();

        for (String chordName : musicChords) {
            Chip chip = createChip(binding.chipGroupChords, chordName);
            chip.setCheckable(false);
            chip.setOnClickListener(v -> showChord(chordName));
            binding.chipGroupChords.addView(chip);
        }
    }

    private void showChord(String chordName) {
        for (Chord chord : ChordParser.parseChords(GuitarAPI.dataChords)) {
            if (chord.getName().equals(chordName)) {
                ChordZoomDialog.show(requireContext(), chord);
                return;
            }
        }
    }

    private void setupProgress() {
        binding.seekBarProgress.setProgress(music.getProgress());
        binding.textProgress.setText(music.getProgress() + "%");
        binding.seekBarProgress.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener() {
            @Override
            public void onProgressChanged(SeekBar seekBar, int progress, boolean fromUser) {
                binding.textProgress.setText(progress + "%");
            }

            @Override
            public void onStartTrackingTouch(SeekBar seekBar) {
            }

            @Override
            public void onStopTrackingTouch(SeekBar seekBar) {
                if (seekBar.getProgress() != music.getProgress()) {
                    guitarAPI.patchMusic(musicId, "progress", seekBar.getProgress());
                }
            }
        });
    }

    private void setupDifficultyChips() {
        ChipGroup chipGroup = binding.chipGroupDifficulty;
        chipGroup.setOnCheckedStateChangeListener(null);
        chipGroup.removeAllViews();

        for (String[] entry : MusicConstants.DIFFICULTY_VALUES) {
            if (entry[0].isEmpty()) continue;
            Chip chip = createChip(chipGroup, entry[1]);
            chip.setTag(entry[0]);
            chip.setCheckable(true);
            chip.setId(View.generateViewId());
            chipGroup.addView(chip);
            chip.setChecked(entry[0].equals(music.getDifficulty()));
        }

        chipGroup.setOnCheckedStateChangeListener((group, checkedIds) -> {
            if (checkedIds.isEmpty()) return;
            Chip selected = group.findViewById(checkedIds.get(0));
            if (selected != null) {
                guitarAPI.patchMusic(musicId, "difficulty", (String) selected.getTag());
            }
        });
    }

    private Chip createChip(ChipGroup parent, String text) {
        Chip chip = (Chip) LayoutInflater.from(requireContext())
                .inflate(R.layout.item_chip_filter, parent, false);
        chip.setText(text);
        return chip;
    }

    private void setupPlayer() {
        binding.listenControls.setVisibility(videoId == null ? View.GONE : View.VISIBLE);

        if (videoId != null && !videoId.equals(loadedVideoId)) {
            loadedVideoId = videoId;
            player.load(videoId, (int) videoStartSeconds);
        }
    }

    private final Runnable timerTick = new Runnable() {
        @Override
        public void run() {
            elapsedSeconds++;
            updateTime();
            timerHandler.postDelayed(this, 1000);
        }
    };

    private void toggleListening() {
        if (isListening) {
            player.pause();
        } else if (hasStarted) {
            player.resume();
        } else {
            player.play(videoStartSeconds);
            hasStarted = true;
        }
        setListening(!isListening);
    }

    private void restart() {
        elapsedSeconds = 0;
        if (isListening) {
            player.play(videoStartSeconds);
            timerHandler.removeCallbacks(timerTick);
            timerHandler.postDelayed(timerTick, 1000);
        } else {
            hasStarted = false;
        }
        updateTime();
    }

    private void setListening(boolean listening) {
        if (listening) {
            timerHandler.postDelayed(timerTick, 1000);
            binding.waveView.start();
        } else {
            timerHandler.removeCallbacks(timerTick);
            binding.waveView.stop();
        }
        isListening = listening;

        binding.textListenTitle.setVisibility(listening ? View.GONE : View.VISIBLE);
        binding.waveView.setVisibility(listening ? View.VISIBLE : View.GONE);
        binding.btnListen.setIconResource(listening ? R.drawable.ic_pause : R.drawable.ic_play);
        binding.btnListen.setContentDescription(listening ? "Pause" : "Écouter");
    }

    private void updateTime() {
        binding.textListenTime.setText(
                String.format("%d:%02d", elapsedSeconds / 60, elapsedSeconds % 60));
    }

    @Override
    public void onChanged(Object o) {
        if (binding == null || !guitarAPI.isMusicCached(musicId)) return;
        binding.getRoot().post(() -> {
            if (binding == null) return;
            processDatas();
            if (music != null) refreshUI();
        });
    }

    @Override
    public void onRefresh() {
        binding.scrollContent.setVisibility(View.GONE);
        ((MainActivity) requireActivity()).showLoading();
        guitarAPI.invalidateMusic(musicId);
        guitarAPI.fetchMusic(musicId);
        guitarAPI.fetchMusicChords(musicId);
    }

    @Override
    public void onPause() {
        super.onPause();
        if (isListening) toggleListening();
    }

    @Override
    public void onDestroyView() {
        super.onDestroyView();
        guitarAPI.removeObserver(GuitarAPI.Resource.MUSIC, this);
        binding = null;
    }
}