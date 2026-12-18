-- Test varag'i (PDF variant) shabloni va o'qituvchining saqlangan varaq sozlamalari.

create table sheet_settings (
    user_id              bigint       primary key references users (id),
    -- CLASSIC, COMPACT, MODERN, OLYMPIAD
    template             varchar(20)  not null,
    school_name          varchar(200),
    sheet_title          varchar(200),
    class_name           varchar(100),
    teacher              varchar(100),
    duration             varchar(50),
    font_size            integer      not null,
    columns_count        integer      not null,
    -- STACKED, GRID, INLINE
    option_layout        varchar(20)  not null,
    student_fields       boolean      not null,
    answer_sheet         boolean      not null,
    key_in_variant       boolean      not null,
    accent_color         varchar(7),
    logo                 bytea,
    logo_content_type    varchar(50),
    updated_at           timestamp(6) with time zone not null
);

alter table generations add column template varchar(20);
