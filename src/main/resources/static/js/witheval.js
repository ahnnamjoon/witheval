(function () {
  async function fetchReadiness() {
    const res = await fetch("/api/readiness", { headers: { Accept: "application/json" } });
    if (!res.ok) {
      throw new Error("서버 응답 오류 (" + res.status + ")");
    }
    return res.json();
  }

  function promptOpenAiBeforeContinue() {
    const msg =
      "OpenAI Judge가 꺼져 있습니다 (OPENAI_API_KEY 미설정).\n\n" +
      "유사도·품질 평가는 LLM 대신 규칙 기반 폴백만 사용됩니다.\n" +
      ".env에 OPENAI_API_KEY를 넣고 애플리케이션을 재시작하는 것을 권장합니다.\n" +
      "(사이드바: 설정 > 연결 / OpenAI API 진단)\n\n" +
      "지금은 폴백으로 계속하시겠습니까?";
    const continueFallback = window.confirm(msg);
    if (continueFallback) {
      return true;
    }
    if (window.confirm("OpenAI 설정 안내 화면으로 이동할까요?")) {
      window.location.href = "/settings/connection";
    }
    return false;
  }

  async function ensureReady(options) {
    const opts = options || {};
    const promptOpenAi = opts.promptOpenAi !== false;
    try {
      const status = await fetchReadiness();
      if (!status.ready) {
        window.alert(status.message || "지금은 실행할 수 없습니다.");
        return false;
      }
      if (promptOpenAi && status.openAiConfigured === false) {
        const ok = promptOpenAiBeforeContinue();
        if (!ok) {
          return false;
        }
      }
      if (opts.warnIfEvaluationInProgress && status.evaluationInProgress) {
        const proceed = window.confirm(
          (status.message || "진행 중인 평가가 있습니다.") +
            "\n그래도 계속하시겠습니까?"
        );
        if (!proceed) {
          return false;
        }
      }
      return true;
    } catch (e) {
      window.alert(
        "실행 여부를 확인하지 못했습니다. 서버가 실행 중인지 확인하세요.\n(" +
          e.message +
          ")"
      );
      return false;
    }
  }

  function resolveConfirmMessage(form) {
    const explicit = form.getAttribute("data-confirm");
    if (explicit && explicit.trim()) {
      return explicit.trim();
    }
    const dynamic = form.getAttribute("data-confirm-dynamic");
    if (dynamic === "evaluation-set") {
      const sel = form.querySelector('[name="setId"]');
      if (sel && sel.options.length) {
        const label = sel.options[sel.selectedIndex].text || "";
        return (
          "「" +
          label +
          "」 질문 세트로 평가를 시작할까요?\n진행 화면으로 이동한 뒤 「질문 실행」으로 Run이 만들어집니다."
        );
      }
    }
    if (form.querySelector(".btn-danger")) {
      return "삭제하면 되돌릴 수 없습니다. 계속할까요?";
    }
    const submitBtn = form.querySelector('button[type="submit"], input[type="submit"]');
    if (submitBtn) {
      const label = (submitBtn.textContent || submitBtn.value || "").trim();
      if (label) {
        return "「" + label + "」을(를) 실행할까요?";
      }
    }
    return "이 작업을 실행할까요?";
  }

  function skipReadinessCheck(form) {
    return form.getAttribute("data-witheval-skip-ready") === "true";
  }

  function bindPostForms() {
    document.querySelectorAll('form[method="post"]').forEach(function (form) {
      if (form.getAttribute("data-witheval-no-confirm") === "true") {
        return;
      }
      if (form.dataset.withevalBound === "1") {
        return;
      }
      form.dataset.withevalBound = "1";
      form.addEventListener("submit", async function (event) {
        if (form.dataset.withevalBypass === "1") {
          form.dataset.withevalBypass = "0";
          return;
        }
        event.preventDefault();
        const confirmMsg = resolveConfirmMessage(form);
        if (!window.confirm(confirmMsg)) {
          return;
        }
        const warnProgress = form.getAttribute("data-warn-evaluation") === "true";
        if (!skipReadinessCheck(form)) {
          const ok = await ensureReady({ warnIfEvaluationInProgress: warnProgress });
          if (!ok) {
            return;
          }
        }
        form.dataset.withevalBypass = "1";
        form.submit();
      });
    });
  }

  function bindGuardedButtons() {
    document.querySelectorAll("[data-witheval-guard]").forEach(function (btn) {
      if (btn.dataset.withevalBound === "1") {
        return;
      }
      btn.dataset.withevalBound = "1";
      btn.addEventListener("click", async function (event) {
        const handlerName = btn.dataset.withevalGuard;
        const confirmMsg =
          btn.getAttribute("data-confirm") ||
          (btn.classList.contains("btn-danger")
            ? "삭제하면 되돌릴 수 없습니다. 계속할까요?"
            : "이 작업을 실행할까요?");
        if (!window.confirm(confirmMsg)) {
          event.preventDefault();
          event.stopPropagation();
          return;
        }
        const warnProgress = btn.getAttribute("data-warn-evaluation") === "true";
        const ok = await ensureReady({ warnIfEvaluationInProgress: warnProgress });
        if (!ok) {
          event.preventDefault();
          event.stopPropagation();
          return;
        }
        if (handlerName && typeof window[handlerName] === "function") {
          event.preventDefault();
          window[handlerName](btn);
        }
      });
    });
  }

  window.WithEval = {
    ensureReady: ensureReady,
    fetchReadiness: fetchReadiness,
    confirm: function (message) {
      return window.confirm(message);
    },
  };

  function bindGuardedLinks() {
    document.querySelectorAll("a.witheval-guarded-link").forEach(function (link) {
      if (link.dataset.withevalBound === "1") {
        return;
      }
      link.dataset.withevalBound = "1";
      link.addEventListener("click", async function (event) {
        event.preventDefault();
        const ok = await ensureReady({});
        if (ok) {
          window.location.href = link.getAttribute("href");
        }
      });
    });
  }

  document.addEventListener("DOMContentLoaded", function () {
    bindPostForms();
    bindGuardedButtons();
    bindGuardedLinks();
  });
})();