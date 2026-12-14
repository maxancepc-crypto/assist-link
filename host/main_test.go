package main

import (
	"net/http"
	"net/http/httptest"
	"testing"
	"time"
)

func TestRequireSessionRejectsMissingToken(t *testing.T) {
	oldToken, oldExpiry := sessions.token, sessions.expires
	t.Cleanup(func() {
		sessions.mu.Lock()
		sessions.token, sessions.expires = oldToken, oldExpiry
		sessions.mu.Unlock()
	})
	sessions.mu.Lock()
	sessions.token = "test-token"
	sessions.expires = time.Now().Add(time.Minute)
	sessions.mu.Unlock()

	called := false
	handler := requireSession(func(w http.ResponseWriter, _ *http.Request) { called = true })
	request := httptest.NewRequest("GET", "/api/info", nil)
	response := httptest.NewRecorder()
	handler(response, request)
	if response.Code != 401 || called {
		t.Fatalf("expected unauthorized response, got %d (called=%v)", response.Code, called)
	}
}

func TestRandomHexLength(t *testing.T) {
	value, err := randomHex(4)
	if err != nil {
		t.Fatal(err)
	}
	if len(value) != 8 {
		t.Fatalf("expected 8 hex characters, got %d", len(value))
	}
}
