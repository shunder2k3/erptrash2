package handler

import (
	"net/http"
	"erp/services/api-gateway/internal/grpcclient"
)

type PMHandler struct{ client *grpcclient.PMClient }
func NewPMHandler(c *grpcclient.PMClient) *PMHandler { return &PMHandler{client: c} }

func (h *PMHandler) CreateProject(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateProject, http.StatusCreated) }
func (h *PMHandler) GetProject(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "projects", h.client.GetProject) }
func (h *PMHandler) ListProjects(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListProjects, "org_id", "status") }
func (h *PMHandler) LogTime(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.LogTime, http.StatusCreated) }
func (h *PMHandler) ListTimesheets(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListTimesheets, "project_id") }
