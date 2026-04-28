package com.erp.pm.domain;

import jakarta.persistence.*;
import lombok.*;
import java.time.LocalDate;
import java.util.UUID;

@Entity @Table(name = "project_phases", schema = "pm")
@Getter @Setter @NoArgsConstructor @AllArgsConstructor @Builder
public class ProjectPhase {
    @Id @GeneratedValue(strategy = GenerationType.UUID) private UUID id;
    @ManyToOne(fetch = FetchType.LAZY) @JoinColumn(name = "project_id", nullable = false) private Project project;
    @Column(nullable = false, length = 200) private String name;
    @Column(name = "start_date") private LocalDate startDate;
    @Column(name = "end_date") private LocalDate endDate;
    @Column(length = 20) @Builder.Default private String status = "draft";
    @Builder.Default private Short seq = 0;
}
