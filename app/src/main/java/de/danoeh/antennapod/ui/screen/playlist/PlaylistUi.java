package de.danoeh.antennapod.ui.screen.playlist;

import android.content.Context;
import android.content.DialogInterface;
import android.text.InputType;
import android.util.Log;
import android.view.LayoutInflater;
import android.view.View;
import android.view.WindowManager;

import androidx.annotation.StringRes;
import androidx.appcompat.app.AlertDialog;
import androidx.fragment.app.Fragment;

import com.google.android.material.dialog.MaterialAlertDialogBuilder;

import org.greenrobot.eventbus.EventBus;

import java.util.concurrent.Callable;

import de.danoeh.antennapod.R;
import de.danoeh.antennapod.event.MessageEvent;
import de.danoeh.antennapod.ui.common.ConfirmationDialog;
import de.danoeh.antennapod.ui.common.databinding.EditTextDialogBinding;
import io.reactivex.rxjava3.android.schedulers.AndroidSchedulers;
import io.reactivex.rxjava3.core.Single;
import io.reactivex.rxjava3.functions.Consumer;
import io.reactivex.rxjava3.schedulers.Schedulers;

final class PlaylistUi {
    private PlaylistUi() {
    }

    static <T> void run(Fragment fragment, Callable<T> task, Consumer<T> onSuccess, @StringRes int errorMessage) {
        View view = fragment.requireView();
        Single.fromCallable(task)
                .subscribeOn(Schedulers.single())
                .observeOn(AndroidSchedulers.mainThread())
                .subscribe(result -> {
                    if (fragment.getView() == view) {
                        onSuccess.accept(result);
                    }
                }, error -> {
                    Log.e("Playlist", "Playlist operation failed", error);
                    if (fragment.getView() == view) {
                        EventBus.getDefault().post(new MessageEvent(fragment.getString(errorMessage)));
                    }
                });
    }

    static void change(Fragment fragment, Runnable task) {
        change(fragment, task, null);
    }

    static void change(Fragment fragment, Runnable task, Runnable onSuccess) {
        run(fragment, () -> {
            try {
                task.run();
                return true;
            } finally {
                EventBus.getDefault().post(new Changed());
            }
        }, ignored -> {
            if (onSuccess != null) {
                onSuccess.run();
            }
        }, R.string.playlist_change_error);
    }

    static void editName(Context context, int title, String name, NameListener listener) {
        EditTextDialogBinding binding = EditTextDialogBinding.inflate(LayoutInflater.from(context));
        binding.textInputLayout.setHint(context.getString(R.string.playlist_name_label));
        binding.textInput.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
        binding.textInput.setSingleLine(true);
        binding.textInput.setText(name);
        binding.textInput.setSelectAllOnFocus(true);

        AlertDialog dialog = new MaterialAlertDialogBuilder(context)
                .setTitle(title)
                .setView(binding.getRoot())
                .setNegativeButton(R.string.cancel_label, null)
                .setPositiveButton(R.string.confirm_label, null)
                .create();
        binding.textInput.requestFocus();
        if (dialog.getWindow() != null) {
            dialog.getWindow().setSoftInputMode(WindowManager.LayoutParams.SOFT_INPUT_STATE_ALWAYS_VISIBLE);
        }
        dialog.show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(button -> {
            String enteredName = binding.textInput.getText() == null
                    ? "" : binding.textInput.getText().toString().trim();
            if (enteredName.isEmpty()) {
                binding.textInputLayout.setError(context.getString(R.string.empty_playlist_name_error));
                return;
            }
            dialog.dismiss();
            listener.onNameEntered(enteredName);
        });
    }

    static void confirm(Context context, int title, int message, Runnable confirmed) {
        new ConfirmationDialog(context, title, message) {
            @Override
            public void onConfirmButtonPressed(DialogInterface dialog) {
                confirmed.run();
            }
        }.createNewDialog().show();
    }

    interface NameListener {
        void onNameEntered(String name);
    }

    static final class Changed {
    }
}
