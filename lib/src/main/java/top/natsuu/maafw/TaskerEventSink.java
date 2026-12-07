package top.natsuu.maafw;

import com.sun.jna.Pointer;
import java.util.Map;

/** Event sink for tasker task notifications. */
public class TaskerEventSink extends EventSink {

    public record TaskerTaskDetail(long taskId, String entry, String uuid, String hash, String reason, Integer status) {

        public TaskerTaskDetail(long taskId, String entry, String uuid, String hash) {
            this(taskId, entry, uuid, hash, null, null);
        }
    }

    protected TaskerEventSink() {
    }

    public void onTaskerTask(Tasker tasker, MaaDef.NotificationType notificationType, TaskerTaskDetail detail) {
    }

    public void onRawNotification(Tasker tasker, String message, Map<String, Object> details) {
    }

    @Override
    protected void onRawNotification(Pointer handle, String message, Map<String, Object> details) {
        Tasker tasker = new Tasker(handle, false);
        MaaDef.NotificationType notificationType = resolveNotificationType(tasker, message, details);
        onRawNotification(tasker, message, details);

        if (message != null && message.startsWith("Tasker.Task")) {
            onTaskerTask(tasker, notificationType,
                    new TaskerTaskDetail(valueOrZero(details.get("task_id")), MaaResultParsers.string(details.get("entry")),
                        MaaResultParsers.string(details.get("uuid")), MaaResultParsers.string(details.get("hash")),
                        MaaResultParsers.string(details.get("reason")), MaaResultParsers.integer(details.get("status"))));
        } else {
            onUnknownNotification(handle, message, details);
        }
    }

    private static MaaDef.NotificationType resolveNotificationType(Tasker tasker, String message, Map<String, Object> details) {
        MaaDef.NotificationType notificationType = notificationType(message);
        Integer status = MaaResultParsers.integer(details.get("status"));
        if (status != null && status == MaaDef.Status.CANCELLED.code()) {
            return MaaDef.NotificationType.CANCELLED;
        }
        if (!details.containsKey("status") && "cancelled".equals(MaaResultParsers.string(details.get("reason")))) {
            if ("Tasker.Task.Failed".equals(message)
                || ("Tasker.Task.Succeeded".equals(message) && !MaaLibrary.isAgentServer() && MaaLibrary.isOpen() && tasker.stopping())) {
                return MaaDef.NotificationType.CANCELLED;
            }
        }
        return notificationType;
    }

    private static long valueOrZero(Object value) {
        Long parsed = MaaResultParsers.longValue(value);
        return parsed == null ? 0L : parsed;
    }
}
