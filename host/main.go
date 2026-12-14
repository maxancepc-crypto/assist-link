package main

import (
	"crypto/rand"
	"crypto/subtle"
	"encoding/hex"
	"encoding/json"
	"errors"
	"flag"
	"fmt"
	"net"
	"net/http"
	"os"
	"runtime"
	"strings"
	"sync"
	"time"
)

const sessionDuration = 30 * time.Minute

type pairRequest struct {
	remote string
	answer chan bool
}

type sessionState struct {
	mu      sync.Mutex
	token   string
	expires time.Time
}

var (
	sharedCode string
	startedAt  = time.Now()
	sessions   sessionState
	pairQueue  = make(chan pairRequest, 4)
)

func main() {
	listen := flag.String("listen", "0.0.0.0:8765", "interface and port to listen on")
	flag.Parse()

	code, err := randomHex(4)
	if err != nil {
		fmt.Fprintln(os.Stderr, "Could not generate pairing code:", err)
		os.Exit(1)
	}
	sharedCode = code

	mux := http.NewServeMux()
	mux.HandleFunc("POST /api/pair", pairHandler)
	mux.HandleFunc("GET /api/info", requireSession(infoHandler))
	mux.HandleFunc("POST /api/action/lock", requireSession(actionHandler("lock")))
	mux.HandleFunc("POST /api/action/notepad", requireSession(actionHandler("notepad")))
	mux.HandleFunc("POST /api/disconnect", requireSession(disconnectHandler))

	server := &http.Server{
		Addr:              *listen,
		Handler:           securityHeaders(mux),
		ReadHeaderTimeout: 5 * time.Second,
		ReadTimeout:       10 * time.Second,
		WriteTimeout:      70 * time.Second,
		IdleTimeout:       30 * time.Second,
	}
	go func() {
		fmt.Printf("AssistLink host listening on %s\n", *listen)
		if err := server.ListenAndServe(); err != nil && !errors.Is(err, http.ErrServerClosed) {
			fmt.Fprintln(os.Stderr, "Server stopped:", err)
			os.Exit(1)
		}
	}()

	fmt.Println("\nAssistLink — session visible et temporaire")
	fmt.Printf("Code d’appairage : %s\n", sharedCode)
	fmt.Println("Partagez ce code uniquement avec la personne autorisée.")
	fmt.Println("À chaque demande, confirmez-la ici. Ctrl+C ferme l’agent.")
	fmt.Println("Réseau privé/VPN uniquement ; ne transférez pas le port vers Internet.")

	for req := range pairQueue {
		fmt.Printf("\nDemande d’appairage depuis %s\n", req.remote)
		fmt.Print("Autoriser cette session ? Tapez OUI pour accepter, ou autre chose pour refuser : ")
		var response string
		_, scanErr := fmt.Scanln(&response)
		approved := scanErr == nil && strings.EqualFold(strings.TrimSpace(response), "oui")
		req.answer <- approved
		if approved {
			fmt.Println("Session autorisée. Elle expire après 30 minutes ou à la déconnexion.")
		} else {
			fmt.Println("Demande refusée.")
		}
	}
}

func pairHandler(w http.ResponseWriter, r *http.Request) {
	var payload struct {
		Code string `json:"code"`
	}
	r.Body = http.MaxBytesReader(w, r.Body, 1024)
	if err := json.NewDecoder(r.Body).Decode(&payload); err != nil {
		writeJSON(w, http.StatusBadRequest, map[string]string{"error": "invalid request"})
		return
	}
	if subtle.ConstantTimeCompare([]byte(payload.Code), []byte(sharedCode)) != 1 {
		writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "invalid pairing code"})
		return
	}

	answer := make(chan bool, 1)
	request := pairRequest{remote: clientIP(r), answer: answer}
	select {
	case pairQueue <- request:
	case <-r.Context().Done():
		return
	default:
		writeJSON(w, http.StatusServiceUnavailable, map[string]string{"error": "host is busy"})
		return
	}

	select {
	case approved := <-answer:
		if !approved {
			writeJSON(w, http.StatusForbidden, map[string]string{"error": "request declined on host"})
			return
		}
		token, err := randomHex(32)
		if err != nil {
			writeJSON(w, http.StatusInternalServerError, map[string]string{"error": "could not create session"})
			return
		}
		sessions.mu.Lock()
		sessions.token = token
		sessions.expires = time.Now().Add(sessionDuration)
		sessions.mu.Unlock()
		writeJSON(w, http.StatusOK, map[string]any{"token": token, "expires_in_seconds": int(sessionDuration.Seconds())})
	case <-time.After(60 * time.Second):
		writeJSON(w, http.StatusRequestTimeout, map[string]string{"error": "host approval timed out"})
	case <-r.Context().Done():
		return
	}
}

func requireSession(next http.HandlerFunc) http.HandlerFunc {
	return func(w http.ResponseWriter, r *http.Request) {
		provided := strings.TrimPrefix(r.Header.Get("Authorization"), "Bearer ")
		sessions.mu.Lock()
		valid := sessions.token != "" && time.Now().Before(sessions.expires) && subtle.ConstantTimeCompare([]byte(provided), []byte(sessions.token)) == 1
		if !time.Now().Before(sessions.expires) {
			sessions.token = ""
		}
		sessions.mu.Unlock()
		if !valid {
			writeJSON(w, http.StatusUnauthorized, map[string]string{"error": "session expired or not authorized"})
			return
		}
		next(w, r)
	}
}

func infoHandler(w http.ResponseWriter, _ *http.Request) {
	hostname, _ := os.Hostname()
	writeJSON(w, http.StatusOK, map[string]any{
		"hostname":       hostname,
		"os":             runtime.GOOS,
		"arch":           runtime.GOARCH,
		"uptime_seconds": int64(time.Since(startedAt).Seconds()),
		"agent":          "AssistLink prototype",
	})
}

func actionHandler(action string) http.HandlerFunc {
	return func(w http.ResponseWriter, _ *http.Request) {
		var err error
		switch action {
		case "lock":
			err = lockWorkstation()
		case "notepad":
			err = launchNotepad()
		}
		if err != nil {
			writeJSON(w, http.StatusNotImplemented, map[string]string{"error": err.Error()})
			return
		}
		writeJSON(w, http.StatusOK, map[string]string{"status": "ok", "action": action})
	}
}

func disconnectHandler(w http.ResponseWriter, _ *http.Request) {
	sessions.mu.Lock()
	sessions.token = ""
	sessions.expires = time.Time{}
	sessions.mu.Unlock()
	writeJSON(w, http.StatusOK, map[string]string{"status": "disconnected"})
}

func securityHeaders(next http.Handler) http.Handler {
	return http.HandlerFunc(func(w http.ResponseWriter, r *http.Request) {
		w.Header().Set("X-Content-Type-Options", "nosniff")
		w.Header().Set("Cache-Control", "no-store")
		next.ServeHTTP(w, r)
	})
}

func writeJSON(w http.ResponseWriter, status int, value any) {
	w.Header().Set("Content-Type", "application/json; charset=utf-8")
	w.WriteHeader(status)
	_ = json.NewEncoder(w).Encode(value)
}

func randomHex(bytes int) (string, error) {
	value := make([]byte, bytes)
	if _, err := rand.Read(value); err != nil {
		return "", err
	}
	return hex.EncodeToString(value), nil
}

func clientIP(r *http.Request) string {
	host, _, err := net.SplitHostPort(r.RemoteAddr)
	if err == nil {
		return host
	}
	return r.RemoteAddr
}
