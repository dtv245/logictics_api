-- Customer reference code and the person to contact at the customer.
-- All nullable: existing customers keep working; code is unique per tenant when present.
ALTER TABLE public.customers ADD COLUMN code varchar(32);
ALTER TABLE public.customers ADD COLUMN contact_name varchar(200);
ALTER TABLE public.customers ADD COLUMN contact_phone varchar(50);
ALTER TABLE public.customers ADD CONSTRAINT ck_customers_code_format
    CHECK (code IS NULL OR code ~ '^[A-Z0-9][A-Z0-9_-]{0,31}$');
CREATE UNIQUE INDEX ux_customers_code ON public.customers (code) WHERE code IS NOT NULL;

-- Cargo lines of a load. The load keeps its own weight/volume (used for pricing); the lines
-- describe what is carried and, when weighed, must add up to the load weight (checked by the API).
CREATE TABLE public.load_items (
    id uuid NOT NULL,
    load_id uuid NOT NULL,
    line_no integer NOT NULL,
    description varchar(500) NOT NULL,
    sku varchar(100),
    quantity integer NOT NULL,
    unit varchar(20) NOT NULL,
    weight_lbs double precision,
    volume_cuft double precision,
    created_at timestamp with time zone NOT NULL DEFAULT now(),
    CONSTRAINT pk_load_items PRIMARY KEY (id),
    CONSTRAINT fk_load_items_load FOREIGN KEY (load_id) REFERENCES public.loads(id) ON DELETE CASCADE,
    CONSTRAINT ux_load_items_line UNIQUE (load_id, line_no),
    CONSTRAINT ck_load_items_line_no CHECK (line_no > 0),
    CONSTRAINT ck_load_items_description CHECK (btrim(description) <> ''),
    CONSTRAINT ck_load_items_quantity CHECK (quantity > 0),
    CONSTRAINT ck_load_items_unit CHECK (unit IN ('PALLET', 'CARTON', 'PIECE', 'BAG', 'DRUM', 'CRATE', 'ROLL', 'OTHER')),
    CONSTRAINT ck_load_items_weight CHECK (weight_lbs IS NULL OR weight_lbs > 0),
    CONSTRAINT ck_load_items_volume CHECK (volume_cuft IS NULL OR volume_cuft > 0)
);
CREATE INDEX ix_load_items_load_id ON public.load_items (load_id);
