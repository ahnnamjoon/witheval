package kr.visitkorea.witheval.service;

final class PlaywrightFailureSupport {

    private PlaywrightFailureSupport() {}

    static boolean isBrowserClosed(Throwable throwable) {
        for (Throwable t = throwable; t != null; t = t.getCause()) {
            String name = t.getClass().getSimpleName();
            if (name.contains("TargetClosed")) {
                return true;
            }
            String msg = t.getMessage();
            if (msg != null
                    && (msg.contains("Target page, context or browser has been closed")
                            || msg.contains("Browser has been closed")
                            || msg.contains("Target closed"))) {
                return true;
            }
        }
        return false;
    }

    static String userFacingMessage(Throwable throwable) {
        if (isBrowserClosed(throwable)) {
            return "브라우저(또는 탭)가 닫혔습니다. 평가를 이어가면 새 브라우저 창에서 다시 시도합니다.";
        }
        String msg = throwable.getMessage();
        if (msg == null || msg.isBlank()) {
            return throwable.getClass().getSimpleName();
        }
        if (msg.length() > 240) {
            return msg.substring(0, 240) + "…";
        }
        return msg;
    }
}