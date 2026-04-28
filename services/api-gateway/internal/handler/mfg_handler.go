package handler

import (
	"net/http"
	"erp/services/api-gateway/internal/grpcclient"
)

type MFGHandler struct{ client *grpcclient.MFGClient }
func NewMFGHandler(c *grpcclient.MFGClient) *MFGHandler { return &MFGHandler{client: c} }

func (h *MFGHandler) CreateBom(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateBom, http.StatusCreated) }
func (h *MFGHandler) GetBom(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "boms", h.client.GetBom) }
func (h *MFGHandler) CreateMO(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateMO, http.StatusCreated) }
func (h *MFGHandler) GetMO(w http.ResponseWriter, r *http.Request) { getByPathID(w, r, "mos", h.client.GetMO) }
func (h *MFGHandler) ListMOs(w http.ResponseWriter, r *http.Request) { queryForward(w, r, h.client.ListMOs, "org_id", "status") }
func (h *MFGHandler) StartMO(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "mos", h.client.StartMO) }
func (h *MFGHandler) CompleteMO(w http.ResponseWriter, r *http.Request) { postWithPathID(w, r, "mos", h.client.CompleteMO) }
func (h *MFGHandler) CreateQC(w http.ResponseWriter, r *http.Request) { postAndReply(w, r, h.client.CreateQC, http.StatusCreated) }
