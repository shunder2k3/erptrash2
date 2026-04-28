package handler

import (
	"net/http"
	"strings"

	"erp/services/api-gateway/internal/grpcclient"
)

type FinHandler struct {
	client *grpcclient.FinClient
}

func NewFinHandler(client *grpcclient.FinClient) *FinHandler {
	return &FinHandler{client: client}
}

// POST /api/v1/fin/accounts
func (h *FinHandler) CreateAccount(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreateAccount(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// GET /api/v1/fin/accounts?org_id=...
func (h *FinHandler) ListAccounts(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"org_id": r.URL.Query().Get("org_id"),
	}
	if at := r.URL.Query().Get("account_type"); at != "" {
		req["account_type"] = at
	}
	result, err := h.client.ListAccounts(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/fin/journal-entries
func (h *FinHandler) CreateJournalEntry(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CreateJournalEntry(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusCreated, result)
}

// POST /api/v1/fin/journal-entries/{id}/post
func (h *FinHandler) PostJournalEntry(w http.ResponseWriter, r *http.Request) {
	parts := strings.Split(r.URL.Path, "/")
	var jeID string
	for i, p := range parts {
		if p == "journal-entries" && i+1 < len(parts) {
			jeID = parts[i+1]
			break
		}
	}
	var req map[string]interface{}
	readJSON(r, &req)
	if req == nil {
		req = make(map[string]interface{})
	}
	req["id"] = jeID
	result, err := h.client.PostJournalEntry(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/fin/journal-entries/{id}
func (h *FinHandler) GetJournalEntry(w http.ResponseWriter, r *http.Request) {
	parts := strings.Split(r.URL.Path, "/")
	var jeID string
	for i, p := range parts {
		if p == "journal-entries" && i+1 < len(parts) {
			jeID = parts[i+1]
			break
		}
	}
	result, err := h.client.GetJournalEntry(r.Context(), map[string]interface{}{"id": jeID})
	if err != nil {
		writeError(w, http.StatusNotFound, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// GET /api/v1/fin/trial-balance?org_id=...&period_id=...
func (h *FinHandler) GetTrialBalance(w http.ResponseWriter, r *http.Request) {
	req := map[string]interface{}{
		"org_id":    r.URL.Query().Get("org_id"),
		"period_id": r.URL.Query().Get("period_id"),
	}
	result, err := h.client.GetTrialBalance(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}

// POST /api/v1/fin/budget-check
func (h *FinHandler) CheckBudget(w http.ResponseWriter, r *http.Request) {
	var req map[string]interface{}
	if err := readJSON(r, &req); err != nil {
		writeError(w, http.StatusBadRequest, "invalid request")
		return
	}
	result, err := h.client.CheckBudget(r.Context(), req)
	if err != nil {
		writeError(w, http.StatusInternalServerError, err.Error())
		return
	}
	writeJSON(w, http.StatusOK, result)
}
