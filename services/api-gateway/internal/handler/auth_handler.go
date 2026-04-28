package handler

import (
	"encoding/json"
	"io"
	"net/http"

	"erp/services/api-gateway/internal/grpcclient"
)

type AuthHandler struct {
	client *grpcclient.AuthClient
}

func NewAuthHandler(client *grpcclient.AuthClient) *AuthHandler {
	return &AuthHandler{client: client}
}

// POST /api/v1/auth/register
func (h *AuthHandler) Register(w http.ResponseWriter, r *http.Request) {
	var req struct {
		OrgID    string `json:"org_id"`
		Username string `json:"username"`
		Email    string `json:"email"`
		Password string `json:"password"`
		FullName string `json:"full_name"`
	}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request body")
		return
	}
	if req.Username == "" || req.Email == "" || req.Password == "" {
		writeError(w, http.StatusBadRequest, "username, email, password required")
		return
	}
	// Default org
	if req.OrgID == "" {
		req.OrgID = "a0000000-0000-0000-0000-000000000001"
	}

	result, err := h.client.Register(r.Context(), req.OrgID, req.Username, req.Email, req.Password, req.FullName)
	if err != nil {
		writeError(w, http.StatusConflict, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// POST /api/v1/auth/login
func (h *AuthHandler) Login(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Username string `json:"username"`
		Password string `json:"password"`
	}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request body")
		return
	}

	result, err := h.client.Login(r.Context(), req.Username, req.Password)
	if err != nil {
		writeError(w, http.StatusUnauthorized, "invalid credentials")
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/auth/refresh
func (h *AuthHandler) Refresh(w http.ResponseWriter, r *http.Request) {
	var req struct {
		RefreshToken string `json:"refresh_token"`
	}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request body")
		return
	}

	result, err := h.client.RefreshToken(r.Context(), req.RefreshToken)
	if err != nil {
		writeError(w, http.StatusUnauthorized, "invalid refresh token")
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/auth/logout
func (h *AuthHandler) Logout(w http.ResponseWriter, r *http.Request) {
	var req struct {
		Token string `json:"token"`
	}
	readJSON(r, &req)
	h.client.Logout(r.Context(), req.Token)
	writeJSON(w, http.StatusOK, map[string]string{"status": "ok"})
}

// GET /api/v1/auth/me  (requires auth middleware)
func (h *AuthHandler) Me(w http.ResponseWriter, r *http.Request) {
	// user_id injected by auth middleware
	userID := r.Context().Value("user_id")
	orgID := r.Context().Value("org_id")
	roles := r.Context().Value("roles")
	writeJSON(w, http.StatusOK, map[string]interface{}{
		"user_id": userID,
		"org_id":  orgID,
		"roles":   roles,
	})
}

// --- Helpers ---

func readJSON(r *http.Request, v interface{}) error {
	body, err := io.ReadAll(io.LimitReader(r.Body, 1<<20)) // 1MB max
	if err != nil {
		return err
	}
	return json.Unmarshal(body, v)
}

func writeJSON(w http.ResponseWriter, status int, v interface{}) {
	w.Header().Set("Content-Type", "application/json")
	w.WriteHeader(status)
	json.NewEncoder(w).Encode(v)
}

func writeError(w http.ResponseWriter, status int, msg string) {
	writeJSON(w, status, map[string]string{"error": msg})
}
