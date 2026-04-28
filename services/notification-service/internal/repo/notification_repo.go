package repo

import (
	"context"
	"time"

	"github.com/jackc/pgx/v5/pgxpool"
)

type Notification struct {
	ID        string    `json:"id"`
	OrgID     string    `json:"org_id"`
	UserID    string    `json:"user_id"`
	Title     string    `json:"title"`
	Body      string    `json:"body"`
	Module    string    `json:"module"`
	RefID     string    `json:"ref_id"`
	IsRead    bool      `json:"is_read"`
	CreatedAt time.Time `json:"created_at"`
}

type NotifRepo struct {
	pool *pgxpool.Pool
}

func NewNotifRepo(pool *pgxpool.Pool) *NotifRepo {
	return &NotifRepo{pool: pool}
}

func (r *NotifRepo) Create(ctx context.Context, n *Notification) error {
	_, err := r.pool.Exec(ctx,
		`INSERT INTO shared.audit_logs(org_id, user_id, action, entity_type, entity_id, new_data)
		 VALUES($1, $2, 'notification', $3, $4, $5)`,
		n.OrgID, n.UserID, n.Module, n.RefID, n.Body)
	return err
}

func (r *NotifRepo) ListByUser(ctx context.Context, userID string, limit int) ([]Notification, error) {
	rows, err := r.pool.Query(ctx,
		`SELECT id, org_id, user_id, action, entity_type, entity_id, new_data::text, created_at
		 FROM shared.audit_logs WHERE user_id = $1 AND action = 'notification'
		 ORDER BY created_at DESC LIMIT $2`, userID, limit)
	if err != nil {
		return nil, err
	}
	defer rows.Close()

	var notifs []Notification
	for rows.Next() {
		var n Notification
		var newData string
		if err := rows.Scan(&n.ID, &n.OrgID, &n.UserID, &n.Title, &n.Module, &n.RefID, &newData, &n.CreatedAt); err != nil {
			continue
		}
		n.Body = newData
		notifs = append(notifs, n)
	}
	return notifs, nil
}
